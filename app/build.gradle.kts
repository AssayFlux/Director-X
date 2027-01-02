import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.util.Properties
import java.security.KeyStore
import java.security.MessageDigest
import java.io.FileOutputStream
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.testing.Test

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.baselineprofile)
}

fun resolveSigningSecret(vararg keys: String): String? {
    return keys.firstNotNullOfOrNull { key ->
        System.getenv(key)?.trim()?.takeIf { it.isNotEmpty() }
    }
}

val appVersionProperties = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val directorXVersionName = appVersionProperties.getProperty("versionName")
    ?: throw GradleException("version.properties must define versionName")
val directorXVersionCode = appVersionProperties.getProperty("versionCode")?.toIntOrNull()
    ?: throw GradleException("version.properties must define an integer versionCode")

val directorXMinSdk = 31
val runtimeNoticeGeneratedDir = layout.buildDirectory.dir("generated/source/runtimeNotices")
val assayFluxBrandAssetsDir = layout.buildDirectory.dir("generated/assets/assayfluxBrand")
val directorXLauncherResDir = layout.buildDirectory.dir("generated/res/directorXLauncher")
val bundledModelAssetsDir = layout.buildDirectory.dir("generated/assets/bundledModels")
val prepareBundledModelAssets by tasks.registering(Copy::class) {
    from(rootProject.file("Models/Audio")) {
        include("SileroVAD/model.onnx", "YAMNet/lite-model_yamnet_tflite_1.tflite", "YAMNet/yamnet_class_map.csv")
    }
    from(rootProject.file("Models/Vision")) {
        include("EfficientDetLite0/efficientdet_lite0_int8.tflite", "PoseLandmarkerLite/pose_landmarker_lite.task")
    }
    from(rootProject.file("Models/Speech")) {
        include("WhisperTinyMultilingual/encoder_model.onnx", "WhisperTinyMultilingual/decoder_model.onnx", "WhisperTinyMultilingual/tokenizer.json")
        include("SherpaTts/Kokoro/model.onnx", "SherpaTts/Kokoro/voices.bin", "SherpaTts/Kokoro/tokens.txt")
        include("SherpaTts/Piper/model.onnx", "SherpaTts/Piper/tokens.txt", "SherpaTts/lexicon-en-us.txt")
    }
    from(rootProject.file("Models/Segmentation")) {
        include("Sam21HieraTiny/**", "SelfieSegmenter/**")
    }
    into(bundledModelAssetsDir)
    doLast {
        // The small tokenizer sidecar is not stored in Git LFS. Fetch it from
        // the exact same immutable upstream revision as the ONNX pair, verify
        // its exact length and SHA-256, then package it for offline VOX use.
        val tokenizerRelativePath = "WhisperTinyMultilingual/tokenizer.json"
        val tokenizerTarget = bundledModelAssetsDir.get().file(tokenizerRelativePath).asFile
        val tokenizerExpectedBytes = 2_480_466L
        val tokenizerExpectedSha256 = "27fc476bfe7f17299480be2273fc0608e4d5a99aba2ab5dec5374b4482d1a566"
        val tokenizerUrl = "https://huggingface.co/onnx-community/whisper-tiny/resolve/6d4fb5abc94227ee92e43fc5091278851eadf8a0/tokenizer.json"

        fun sha256Hex(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count > 0) digest.update(buffer, 0, count)
                }
            }
            return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        }

        if (!tokenizerTarget.isFile || tokenizerTarget.length() != tokenizerExpectedBytes ||
            sha256Hex(tokenizerTarget) != tokenizerExpectedSha256) {
            check(tokenizerTarget.parentFile.isDirectory || tokenizerTarget.parentFile.mkdirs()) {
                "Unable to create the bundled multilingual Whisper tokenizer directory"
            }
            val staged = File(tokenizerTarget.parentFile, ".${tokenizerTarget.name}.partial")
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                var copied = 0L
                val connection = URL(tokenizerUrl).openConnection().apply {
                    connectTimeout = 30_000
                    readTimeout = 60_000
                    useCaches = false
                }
                connection.getInputStream().use { input ->
                    FileOutputStream(staged).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            if (count == 0) continue
                            check(copied <= tokenizerExpectedBytes - count) {
                                "Whisper tokenizer download exceeded its pinned byte limit"
                            }
                            copied += count
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                        }
                        output.fd.sync()
                    }
                }
                val actualSha256 = digest.digest().joinToString("") { byte ->
                    "%02x".format(byte.toInt() and 0xff)
                }
                check(copied == tokenizerExpectedBytes && actualSha256 == tokenizerExpectedSha256) {
                    "Whisper tokenizer failed pinned length/SHA-256 verification"
                }
                try {
                    Files.move(
                        staged.toPath(), tokenizerTarget.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE,
                    )
                } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                    Files.move(staged.toPath(), tokenizerTarget.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
            } catch (failure: Exception) {
                staged.delete()
                throw GradleException("Unable to fetch and verify the pinned multilingual Whisper tokenizer", failure)
            } finally {
                staged.delete()
            }
        }

        val requiredAssets = listOf(
            "SileroVAD/model.onnx",
            "YAMNet/lite-model_yamnet_tflite_1.tflite",
            "YAMNet/yamnet_class_map.csv",
            "EfficientDetLite0/efficientdet_lite0_int8.tflite",
            "PoseLandmarkerLite/pose_landmarker_lite.task",
            "WhisperTinyMultilingual/encoder_model.onnx",
            "WhisperTinyMultilingual/decoder_model.onnx",
            "WhisperTinyMultilingual/tokenizer.json",
            "SelfieSegmenter/SelfieSegmenter.tflite",
            "Sam21HieraTiny/Sam2Encoder.onnx",
            "Sam21HieraTiny/Sam2Decoder.onnx",
            "SherpaTts/Kokoro/model.onnx",
            "SherpaTts/Kokoro/voices.bin",
            "SherpaTts/Kokoro/tokens.txt",
            "SherpaTts/Piper/model.onnx",
            "SherpaTts/Piper/tokens.txt",
            "SherpaTts/lexicon-en-us.txt",
        )
        val missing = requiredAssets.filter { relative ->
            val file = bundledModelAssetsDir.get().file(relative).asFile
            !file.isFile || file.length() == 0L
        }
        check(missing.isEmpty()) {
            "Bundled offline model payloads missing from Android assets: ${missing.joinToString()}"
        }

        // A Git LFS pointer is a non-empty text file, so existence/size checks
        // alone can accidentally package a pointer as an ONNX/TFLite model.
        val unresolvedLfsPointers = requiredAssets.filter { relative ->
            val file = bundledModelAssetsDir.get().file(relative).asFile
            file.isFile && file.inputStream().bufferedReader().use { reader ->
                reader.readLine()?.trim() == "version https://git-lfs.github.com/spec/v1"
            }
        }
        check(unresolvedLfsPointers.isEmpty()) {
            "Bundled model assets contain unresolved Git LFS pointers: ${unresolvedLfsPointers.joinToString()}. " +
                "Fetch the LFS objects before building; pointer files must never be packaged as model weights."
        }
        // Verify the exact payload bytes, not merely presence/size. These digests
        // are kept in sync with BundledModelAssets.Payload and the asset-rights register.
        val expectedAssetSha256 = mapOf(
            "SileroVAD/model.onnx" to "a4a068cd6cf1ea8355b84327595838ca748ec29a25bc91fc82e6c299ccdc5808",
            "YAMNet/lite-model_yamnet_tflite_1.tflite" to "141fba1cdaae842c816f28edc4937e8b4f0af4c8df21862ccc6b52dc567993c3",
            "YAMNet/yamnet_class_map.csv" to "cdf24d193e196d9e95912a2667051ae203e92a2ba09449218ccb40ef787c6df2",
            "EfficientDetLite0/efficientdet_lite0_int8.tflite" to "0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb",
            "PoseLandmarkerLite/pose_landmarker_lite.task" to "59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a",
            "WhisperTinyMultilingual/encoder_model.onnx" to "6642befb640f950d4a8cbbd17834d59e7e75f575b81ccf213e06b050623ab1dd",
            "WhisperTinyMultilingual/decoder_model.onnx" to "ab79e3f2a9a3d98f159f853a3172120a38af7eb5f7863d706aa7d39c228f009e",
            "WhisperTinyMultilingual/tokenizer.json" to tokenizerExpectedSha256,
            "SelfieSegmenter/SelfieSegmenter.tflite" to "191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b",
            "Sam21HieraTiny/Sam2Encoder.onnx" to "4fda6e68561e27808cedffa8689749a622bba5f11ba66f4ca4e3a8a9f6360db5",
            "Sam21HieraTiny/Sam2Decoder.onnx" to "0ae944e08e55814c19afa4d143ef07b1a3dbad2decd77c15ec3ab220b9f57247",
            "SherpaTts/Kokoro/model.onnx" to "e0530c5031c03c5dc957edfc6d72582c2246e9b4566643ff67eeb03610c11641",
            "SherpaTts/Kokoro/voices.bin" to "a372c67b056ef0b695c375d39b99630d23fb07ad4c8d87aa32a19a62fca523ad",
            "SherpaTts/Kokoro/tokens.txt" to "4f31c71282d14af4e926cd12462078fe9d20d00c589e63fe2750a8f56d6d7f7b",
            "SherpaTts/Piper/model.onnx" to "96a843df9c4da007e0fc224816cc6020fdc3482b47cb2684b8aab11fec8385ca",
            "SherpaTts/Piper/tokens.txt" to "87c8ef66eae5473ed0cc0366b3964c736ca6c5f676c979522ea31234e47430b9",
            "SherpaTts/lexicon-en-us.txt" to "8b67ae549a465eee78f92ecb74644ad90c3c58ce65f19c68baf85878a10ef73a",
        )
        val checksumMismatches = expectedAssetSha256.mapNotNull { (relative, expected) ->
            val actual = sha256Hex(bundledModelAssetsDir.get().file(relative).asFile)
            if (actual == expected) null else "$relative (expected $expected, got $actual)"
        }
        check(checksumMismatches.isEmpty()) {
            "Bundled model payload SHA-256 verification failed: ${checksumMismatches.joinToString()}"
        }
        val totalBytes = requiredAssets.sumOf { bundledModelAssetsDir.get().file(it).asFile.length() }
        println("Verified ${requiredAssets.size} bundled offline model payloads (${totalBytes / 1_000_000} MB)")
    }
}
// Use the standard Firebase Android client file as the checked-in public
// configuration fallback. Explicit Gradle properties/environment variables
// take precedence for CI and owner-controlled overrides. This project uses
// manual FirebaseOptions initialization, so the Google Services Gradle plugin
// is intentionally not applied.
val firebaseConfigFile = rootProject.file("app/google-services.json")
val firebaseConfig = if (firebaseConfigFile.isFile) {
    JsonSlurper().parse(firebaseConfigFile) as? Map<*, *>
        ?: throw GradleException("app/google-services.json must contain a JSON object.")
} else emptyMap<Any, Any>()
val firebaseProjectInfo = firebaseConfig["project_info"] as? Map<*, *> ?: emptyMap<Any, Any>()
val firebaseClients = firebaseConfig["client"] as? List<*> ?: emptyList<Any>()
val firebaseClient = firebaseClients
    .filterIsInstance<Map<*, *>>()
    .firstOrNull { client ->
        val info = client["client_info"] as? Map<*, *> ?: emptyMap<Any, Any>()
        val android = info["android_client_info"] as? Map<*, *> ?: emptyMap<Any, Any>()
        android["package_name"] == "com.directorx.editor"
    }
val firebaseClientInfo = firebaseClient?.get("client_info") as? Map<*, *> ?: emptyMap<Any, Any>()
// Firebase API keys are supplied only through an owner-controlled Gradle property
// or environment variable; never read them from the checked-in client config.
val firebaseAppIdFromJson = firebaseClientInfo["mobilesdk_app_id"] as? String ?: ""
val firebaseAppId = providers.gradleProperty("directorxFirebaseAppId")
    .orElse(providers.environmentVariable("DIRECTORX_FIREBASE_APP_ID"))
    .orElse(firebaseAppIdFromJson).getOrElse("")
val firebaseApiKey = providers.gradleProperty("directorxFirebaseApiKey")
    .orElse(providers.environmentVariable("DIRECTORX_FIREBASE_API_KEY"))
    .getOrElse("")
val firebaseProjectId = providers.gradleProperty("directorxFirebaseProjectId")
    .orElse(providers.environmentVariable("DIRECTORX_FIREBASE_PROJECT_ID"))
    .orElse(firebaseProjectInfo["project_id"] as? String ?: "").getOrElse("")
val firebaseFunctionsRegion = providers.gradleProperty("directorxFirebaseFunctionsRegion")
    .orElse(providers.environmentVariable("DIRECTORX_FIREBASE_FUNCTIONS_REGION")).getOrElse("us-central1")
if (firebaseConfigFile.isFile && firebaseClient == null) {
    throw GradleException("app/google-services.json has no Android client for applicationId com.directorx.editor.")
}
val releaseBuildRequested = gradle.startParameter.taskNames.any { requestedTask ->
    val taskName = requestedTask.substringAfterLast(':')
    taskName.contains("Release", ignoreCase = true) ||
        taskName.equals("assemble", ignoreCase = true) ||
        taskName.equals("bundle", ignoreCase = true) ||
        taskName.equals("build", ignoreCase = true)
}
if (releaseBuildRequested && (firebaseAppId.isBlank() || firebaseApiKey.isBlank() || firebaseProjectId.isBlank())) {
    throw GradleException(
        "Production release requires directorxFirebaseAppId, directorxFirebaseApiKey and directorxFirebaseProjectId Gradle properties (or DIRECTORX_FIREBASE_* environment variables)."
    )
}

// Resolve Robolectric's Android 15 preinstrumented runtime through Gradle (with
// Gradle's dependency cache/retries) before tests start. Robolectric's own
// MavenArtifactFetcher bypasses Gradle's network handling, so it is unreliable
// on hosted CI. SDK 35 is pinned by app/src/test/resources/robolectric.properties.
val robolectricAndroidAllConfiguration = configurations.create("robolectricAndroidAll") {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}
dependencies.add(
    robolectricAndroidAllConfiguration.name,
    "org.robolectric:android-all-instrumented:${libs.versions.robolectricAndroidAll.get()}",
)
val robolectricPreinstrumentedDir = layout.buildDirectory.dir("robolectric/preinstrumented")
val prepareRobolectricAndroidAll by tasks.registering(Copy::class) {
    from(robolectricAndroidAllConfiguration)
    into(robolectricPreinstrumentedDir)
}
val validateDirectorXBranding by tasks.registering(Exec::class) {
    group = "branding"
    description = "Validates selected branding assets and repository configuration."
    inputs.file(rootProject.file("Assets/Branding/branding.json"))
    inputs.file(rootProject.file("scripts/validate_branding.py"))
    inputs.dir(rootProject.file("Assets"))
    commandLine("python3", rootProject.file("scripts/validate_branding.py").absolutePath)
}
val generateDirectorXLauncherIcons by tasks.registering(Exec::class) {
    group = "branding"
    description = "Generates Android launcher resources from the selected PNG icon and splash resources from the selected SVG logo."
    inputs.file(rootProject.file("Assets/Branding/branding.json"))
    inputs.dir(rootProject.file("Assets"))
    inputs.file(rootProject.file("scripts/generate_launcher_icons.py"))
    outputs.dir(directorXLauncherResDir)
    commandLine("python3", rootProject.file("scripts/generate_launcher_icons.py").absolutePath,
        "--output", directorXLauncherResDir.get().asFile.absolutePath)
}
val copyAssayFluxBrandAssets by tasks.registering(Copy::class) {
    from(rootProject.file("Assets")) {
        include("Director X Logo .svg", "Director X Launcher Icon.png")
    }
    into(assayFluxBrandAssetsDir)
}
// QA unit/instrumentation variants must use one base APK for the dynamic
// SigLIP2 feature. ABI-split outputs can leave AGP's dynamic-feature resource
// linker without a matching processed-resource output. Production AABs also
// disable APK splits; release APK assembly keeps the normal per-ABI behavior.
val disableAbiSplitsForTask = gradle.startParameter.taskNames.any { taskName ->
    val task = taskName.substringAfterLast(':')
    task.startsWith("bundle", ignoreCase = true) ||
        task.contains("Qa", ignoreCase = true)
}
val isPlayBundleTask = gradle.startParameter.taskNames.any { taskName ->
    taskName.substringAfterLast(':').equals("bundleRelease", ignoreCase = true)
}

android {
    dynamicFeatures += setOf(":siglip2runtime")
    packaging {
        jniLibs {
            // Sherpa-ONNX ships libonnxruntime.so inside its AAR while the app
            // also uses the standalone ONNX Runtime AAR for Whisper/SAM/Granite.
            // Keep one shared runtime library in the APK; Java APIs remain from
            // onnxruntime-android and the Sherpa JNI bridge links to that SONAME.
            pickFirsts += "**/libonnxruntime.so"
            // The Play App Bundle contains the ARM64-only SigLIP2 dynamic
            // feature. Filter non-ARM64 native payloads from the base module
            // for this bundle task so bundletool sees the same ABI set.
            if (isPlayBundleTask) {
                excludes += listOf("**/armeabi-v7a/**", "**/x86/**", "**/x86_64/**")
            }
        }
    }
    namespace = "com.directorx.editor"
    compileSdk = 37
    compileSdkMinor = 0
    // Pin the Android NDK used by the direct upstream native toolchain. AGP needs its
    // LLVM tools to extract SYMBOL_TABLE payloads from packaged JNI libraries.
    ndkVersion = "27.3.13750724"

    defaultConfig {
        applicationId = "com.directorx.editor"
        minSdk = directorXMinSdk
        targetSdk = 37
        versionCode = directorXVersionCode
        versionName = directorXVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testBuildType = "qa"

        // Passive, opt-in update check for sideload / GitHub-release installs.
        // A privacy-store fork (e.g. F-Droid) can override this to `false` to
        // compile the network version check out entirely; the Settings toggle
        // then never appears and UpdateChecker short-circuits to Unavailable.
        buildConfigField("boolean", "UPDATE_CHECK_AVAILABLE", "false")
        buildConfigField("boolean", "LOCAL_NETWORK_STREAMING_ENABLED", "false")
        buildConfigField("boolean", "QA_TIMELINE_HARNESS_ENABLED", "false")
        buildConfigField("String", "FIREBASE_APP_ID", JsonOutput.toJson(firebaseAppId))
        buildConfigField("String", "FIREBASE_API_KEY", JsonOutput.toJson(firebaseApiKey))
        buildConfigField("String", "FIREBASE_PROJECT_ID", JsonOutput.toJson(firebaseProjectId))
        buildConfigField("String", "FIREBASE_FUNCTIONS_REGION", JsonOutput.toJson(firebaseFunctionsRegion))

        // The on-demand SigLIP2 dynamic feature contains Qualcomm QNN and
        // DJL tokenizer native libraries for arm64-v8a only. Android App Bundles
        // require every native-bearing module to expose the same ABI set, so the
        // Play AAB is deliberately arm64-only. Standalone APK builds retain the
        // established four-ABI matrix (including the universal APK).
        ndk {
            abiFilters += if (isPlayBundleTask) {
                listOf("arm64-v8a")
            } else {
                listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            }
        }
        externalNativeBuild {
            cmake {
                arguments += listOf("-DDIRECTORX_APP_NATIVE_API=$directorXMinSdk")
                cppFlags += listOf("-std=c++20", "-fvisibility=hidden")
            }
        }
    }

    signingConfigs {
        create("release") {
            val props = Properties()
            val propsFile = rootProject.file("keystore.properties")
            if (propsFile.exists()) {
                props.load(propsFile.inputStream())
                val storePath = (props["storeFile"] as? String)?.trim()
                val storePass = (props["storePassword"] as? String)?.trim()
                val alias = (props["keyAlias"] as? String)?.trim()
                val keyPass = (props["keyPassword"] as? String)?.trim()
                if (!storePath.isNullOrBlank() && !storePass.isNullOrBlank() && !alias.isNullOrBlank() && !keyPass.isNullOrBlank()) {
                    storeFile = rootProject.file(storePath)
                    storePassword = storePass
                    keyAlias = alias
                    keyPassword = keyPass
                }
            } else {
                val storePath = resolveSigningSecret("DIRECTORX_STORE_FILE")
                val storePass = resolveSigningSecret("DIRECTORX_STORE_PASSWORD", "DIRECTORX_KS_PASS")
                val alias = resolveSigningSecret("DIRECTORX_KEY_ALIAS")
                val keyPass = resolveSigningSecret("DIRECTORX_KEY_PASSWORD", "DIRECTORX_KEY_PASS")
                if (!storePath.isNullOrBlank() && !storePass.isNullOrBlank() && !alias.isNullOrBlank() && !keyPass.isNullOrBlank()) {
                    storeFile = rootProject.file(storePath)
                    storePassword = storePass
                    keyAlias = alias
                    keyPassword = keyPass
                }
            }
        }
    }

    buildTypes {
        debug {
            isPseudoLocalesEnabled = true
        }
        release {
            // Include native symbol tables in the production AAB for Play Console
            // native-crash symbolication. SYMBOL_TABLE keeps the symbol payload
            // smaller than FULL while preserving function names.
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Never fall back to the debug key. Android refuses an in-place update
            // when the signing certificate changes, and Director X projects live in
            // app-private storage -- signing a release with a different key strands
            // every installed user with no migration path. The release build fails
            // loudly instead, and `verifyReleaseSigningIdentity` proves the resolved
            // key is the one every published release already carries.
            signingConfig = signingConfigs.getByName("release")
        }
        create("streaming") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".streaming"
            versionNameSuffix = ""
            matchingFallbacks += listOf("debug")
            buildConfigField("boolean", "LOCAL_NETWORK_STREAMING_ENABLED", "true")
        }
        create("qa") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".qa"
            versionNameSuffix = ""
            matchingFallbacks += listOf("debug")
            buildConfigField("boolean", "QA_TIMELINE_HARNESS_ENABLED", "true")
        }
    }

    // The bundled FFmpeg, ONNX Runtime, MediaPipe, and DeepFilterNet native
    // libraries dominate the package: a single universal APK carries every ABI's
    // copy of all four, which is why the published artifact is ~350 MB while a
    // device only ever loads one ABI. Per-ABI APKs cut what a user downloads by
    // roughly three quarters; the universal APK is still produced for anyone who
    // cannot determine their ABI or who sideloads across devices.
    splits {
        abi {
            isEnable = !disableAbiSplitsForTask
            // Keep a stable universal output identity when ABI splits are
            // disabled for QA and Play AAB tasks. AGP's dynamic-feature resource
            // linker otherwise looks for a non-universal empty-filter output
            // that the base module does not publish.
            isUniversalApk = true
            if (!disableAbiSplitsForTask) {
                reset()
                include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Return default values (0/null/false) for un-mocked Android framework methods
    // in plain JVM unit tests instead of throwing `Method X not mocked. See ...`.
    // Matches the pragmatic testing approach used across the engine -- we test
    // pure Kotlin logic on the JVM rather than standing up Robolectric for every
    // small unit test. Instrumentation tests remain the path for anything that
    // legitimately needs the Android runtime.
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        managedDevices {
            localDevices {
                create("directorXApi37") {
                    device = "Pixel 6"
                    apiLevel = 37
                    systemImageSource = "google"
                    testedAbi = "x86_64"
                }
            }
        }
    }

    sourceSets {
        getByName("main").java.directories.add(runtimeNoticeGeneratedDir.get().asFile.absolutePath)
        // AGP 9 built-in Kotlin compiles custom Kotlin roots from the
        // AndroidSourceSet.kotlin directories, not AndroidSourceSet.java.
        getByName("main").kotlin.directories.add("$rootDir/MADAM/platform/android/src/main/java")
        getByName("test").kotlin.directories.add("$rootDir/MADAM/tests/android/src/test/java")
        getByName("main").assets.srcDir(assayFluxBrandAssetsDir.get().asFile)
        // Only runtime-required, verified model payloads enter the APK. Legacy
        // source archives, unused voices and export tooling remain out of the package.
        getByName("main").assets.srcDir(bundledModelAssetsDir.get().asFile)
        getByName("main").res.srcDir(directorXLauncherResDir.get().asFile)
        getByName("androidTest").assets.directories += "$projectDir/schemas"
    }

    androidResources {
        // ONNX, voice embeddings and TFLite are already compressed/opaque
        // binary payloads; store them uncompressed for direct file extraction.
        noCompress += listOf("onnx", "bin", "tflite", "safetensors")
    }

    lint {
        baseline = file("lint-baseline.xml")
        abortOnError = true
        htmlReport = true
        sarifReport = true
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(validateDirectorXBranding, copyAssayFluxBrandAssets, generateDirectorXLauncherIcons)
}

composeCompiler {
    reportsDestination = layout.buildDirectory.dir("compose_metrics")
    metricsDestination = layout.buildDirectory.dir("compose_metrics")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

data class RuntimeLicenseInfo(
    val licenseName: String,
    val licenseText: String,
    val licenseUrl: String,
    val projectUrl: String,
)

data class RuntimeLicensePolicy(
    val groupPrefixes: List<String>,
    val license: RuntimeLicenseInfo,
)

data class GeneratedRuntimeNotice(
    val name: String,
    val version: String,
    val artifact: String,
    val license: RuntimeLicenseInfo,
    val sourceOfferText: String? = null,
    val complianceNote: String? = null,
    val origin: String,
)

val apacheLicense = RuntimeLicenseInfo(
    licenseName = "Apache License 2.0",
    licenseText = "Apache License 2.0. Redistribution must preserve the license and required notices; the software is provided without warranties under the Apache terms.",
    licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0.txt",
    projectUrl = "https://www.apache.org/",
)
val mitLicense = RuntimeLicenseInfo(
    licenseName = "MIT License",
    licenseText = "MIT License. Redistribution must keep the copyright and permission notices; the software is provided without warranties.",
    licenseUrl = "https://opensource.org/license/mit/",
    projectUrl = "https://opensource.org/license/mit/",
)
val qualcommAiHubModelLicense = RuntimeLicenseInfo(
    licenseName = "Qualcomm AI Hub Model License",
    licenseText = "Qualcomm AI Hub Model License. Use and redistribution are governed by the published Qualcomm license; review and accept its terms before installing the optional QNN runtime.",
    licenseUrl = "https://softwarecenter.qualcomm.com/api/download/software/licenses/ai_model_hub/v1/LICENSE.pdf",
    projectUrl = "https://www.qualcomm.com/",
)
val bsd2License = RuntimeLicenseInfo(
    licenseName = "BSD 2-Clause License",
    licenseText = "BSD 2-Clause License. Redistribution must preserve the copyright notice, conditions, and disclaimer.",
    licenseUrl = "https://opensource.org/license/bsd-2-clause/",
    projectUrl = "https://opensource.org/license/bsd-2-clause/",
)
val bsd3License = RuntimeLicenseInfo(
    licenseName = "BSD 3-Clause License",
    licenseText = "BSD 3-Clause License. Redistribution must preserve the copyright notice, conditions, and disclaimer.",
    licenseUrl = "https://opensource.org/license/bsd-3-clause/",
    projectUrl = "https://opensource.org/license/bsd-3-clause/",
)
val androidSdkLicense = RuntimeLicenseInfo(
    licenseName = "Android Software Development Kit License Agreement",
    licenseText = "Google Play Billing Library is provided under Google's Android Software Development Kit License Agreement and is not an open-source component. Review the full agreement before redistribution.",
    licenseUrl = "https://developer.android.com/studio/terms",
    projectUrl = "https://developer.android.com/google/play/billing",
)
val cc0License = RuntimeLicenseInfo(
    licenseName = "Creative Commons Zero 1.0 Universal (CC0-1.0)",
    licenseText = "The work is dedicated to the public domain under CC0 1.0 Universal.",
    licenseUrl = "https://creativecommons.org/publicdomain/zero/1.0/legalcode",
    projectUrl = "https://www.reactive-streams.org/",
)
val iscLicense = RuntimeLicenseInfo(
    licenseName = "ISC License",
    licenseText = "ISC License. Permission to use, copy, modify, and distribute is granted subject to the included copyright and disclaimer.",
    licenseUrl = "https://opensource.org/license/isc-license-txt/",
    projectUrl = "https://opensource.org/license/isc-license-txt/",
)
val lgpl3License = RuntimeLicenseInfo(
    licenseName = "GNU Lesser General Public License Version 3",
    licenseText = "GNU LGPL v3. Redistribution must preserve the license and corresponding notices.",
    licenseUrl = "https://www.gnu.org/licenses/lgpl-3.0.txt",
    projectUrl = "https://www.gnu.org/licenses/lgpl-3.0.html",
)
val lgpl21License = RuntimeLicenseInfo(
    licenseName = "GNU Lesser General Public License Version 2.1 or later",
    licenseText = "GNU LGPL v2.1 or later. Redistribution must preserve the license and corresponding notices.",
    licenseUrl = "https://www.gnu.org/licenses/old-licenses/lgpl-2.1.txt",
    projectUrl = "https://www.gnu.org/licenses/lgpl-2.1.html",
)
val freetypeLicense = RuntimeLicenseInfo(
    licenseName = "FreeType License",
    licenseText = "FreeType License. Redistribution must preserve the license and its notices.",
    licenseUrl = "https://freetype.org/license.html",
    projectUrl = "https://freetype.org/",
)
val libpngLicense = RuntimeLicenseInfo(
    licenseName = "libpng License",
    licenseText = "libpng License. Redistribution must preserve the copyright notice and disclaimer.",
    licenseUrl = "http://www.libpng.org/pub/png/src/libpng-LICENSE.txt",
    projectUrl = "http://www.libpng.org/pub/png/libpng.html",
)
val llvmExceptionLicense = RuntimeLicenseInfo(
    licenseName = "Apache License 2.0 with LLVM exception",
    licenseText = "Apache License 2.0 with the LLVM exception. Redistribution must preserve the license and exception text.",
    licenseUrl = "https://llvm.org/LICENSE.txt",
    projectUrl = "https://llvm.org/",
)

fun RuntimeLicenseInfo.forProject(projectUrl: String): RuntimeLicenseInfo = copy(projectUrl = projectUrl)

val runtimeLicensePolicies = listOf(
    RuntimeLicensePolicy(listOf("com.android.billingclient"), androidSdkLicense),
    RuntimeLicensePolicy(listOf("org.reactivestreams"), cc0License),
    RuntimeLicensePolicy(listOf("org.tensorflow"), apacheLicense.forProject("https://www.tensorflow.org/lite")),
    RuntimeLicensePolicy(listOf("com.google.protobuf"), bsd3License),
    RuntimeLicensePolicy(listOf("com.google.code.findbugs"), bsd3License),
    RuntimeLicensePolicy(listOf("com.microsoft.onnxruntime"), mitLicense.forProject("https://onnxruntime.ai/")),
    RuntimeLicensePolicy(listOf("com.github.k2-fsa.sherpa-onnx"), apacheLicense.forProject("https://github.com/k2-fsa/sherpa-onnx")),
    RuntimeLicensePolicy(listOf("org.checkerframework"), mitLicense.forProject("https://checkerframework.org/")),
    RuntimeLicensePolicy(listOf("androidx"), apacheLicense.forProject("https://developer.android.com/jetpack")),
    RuntimeLicensePolicy(listOf("org.jetbrains.androidx"), apacheLicense.forProject("https://github.com/JetBrains")),
    RuntimeLicensePolicy(listOf("org.jetbrains.compose"), apacheLicense.forProject("https://github.com/JetBrains/compose-multiplatform")),
    RuntimeLicensePolicy(listOf("org.jetbrains.kotlinx"), apacheLicense.forProject("https://github.com/Kotlin")),
    RuntimeLicensePolicy(listOf("org.jetbrains.kotlin"), apacheLicense.forProject("https://kotlinlang.org/")),
    RuntimeLicensePolicy(listOf("org.jetbrains"), apacheLicense.forProject("https://github.com/JetBrains")),
    RuntimeLicensePolicy(listOf("com.airbnb.android"), apacheLicense.forProject("https://github.com/airbnb/lottie-android")),
    RuntimeLicensePolicy(listOf("com.google.dagger"), apacheLicense.forProject("https://dagger.dev/")),
    RuntimeLicensePolicy(listOf("com.google.mediapipe"), apacheLicense.forProject("https://mediapipe.dev/")),
    RuntimeLicensePolicy(listOf("com.google.firebase"), apacheLicense.forProject("https://firebase.google.com/")),
    RuntimeLicensePolicy(listOf("com.google.android.gms", "com.google.android.play"), androidSdkLicense),
    RuntimeLicensePolicy(listOf("com.google.android.datatransport"), apacheLicense.forProject("https://github.com/firebase/firebase-android-sdk")),
    RuntimeLicensePolicy(listOf("com.google.flogger"), apacheLicense.forProject("https://google.github.io/flogger/")),
    RuntimeLicensePolicy(listOf("com.google.guava"), apacheLicense.forProject("https://github.com/google/guava")),
    RuntimeLicensePolicy(listOf("com.google.j2objc"), apacheLicense.forProject("https://github.com/google/j2objc")),
    RuntimeLicensePolicy(listOf("com.google.errorprone"), apacheLicense.forProject("https://errorprone.info/")),
    RuntimeLicensePolicy(listOf("com.google"), apacheLicense.forProject("https://developers.google.com/")),
    RuntimeLicensePolicy(listOf("com.squareup.okhttp3"), apacheLicense.forProject("https://square.github.io/okhttp/")),
    RuntimeLicensePolicy(listOf("com.squareup.okio"), apacheLicense.forProject("https://square.github.io/okio/")),
    RuntimeLicensePolicy(listOf("io.coil-kt.coil3"), apacheLicense.forProject("https://github.com/coil-kt/coil")),
    RuntimeLicensePolicy(listOf("io.github.kaleyravideo"), apacheLicense.forProject("https://github.com/KaleyraVideo/AndroidDeepFilterNet")),
    RuntimeLicensePolicy(listOf("jakarta.inject"), apacheLicense.forProject("https://github.com/jakartaee/inject")),
    RuntimeLicensePolicy(listOf("javax.inject"), apacheLicense.forProject("https://github.com/javax-inject/javax-inject")),
    RuntimeLicensePolicy(listOf("org.jspecify"), apacheLicense.forProject("https://jspecify.dev/")),
    RuntimeLicensePolicy(listOf("commons-codec"), apacheLicense.forProject("https://commons.apache.org/proper/commons-codec/")),
    RuntimeLicensePolicy(listOf("commons-io"), apacheLicense.forProject("https://commons.apache.org/proper/commons-io/")),
    RuntimeLicensePolicy(listOf("net.java.dev.jna"), lgpl21License.forProject("https://github.com/java-native-access/jna")),
    RuntimeLicensePolicy(listOf("org.apache.commons"), apacheLicense.forProject("https://commons.apache.org/")),
    RuntimeLicensePolicy(listOf("org.slf4j"), mitLicense.forProject("https://www.slf4j.org/")),
)

fun runtimeLicenseFor(group: String, artifact: String): RuntimeLicenseInfo? {
    // Several optional-feature artifacts share a Maven group but carry distinct
    // licenses. Resolve those coordinates before applying broad group policies.
    if (group == "com.qualcomm.qti" && artifact == "qnn-runtime") return qualcommAiHubModelLicense
    if (group == "com.qualcomm.qti" && artifact == "onnxruntime-android-qnn") {
        return mitLicense.forProject("https://github.com/onnxruntime/onnxruntime-qnn")
    }
    if (group == "com.google.android.play" && artifact == "feature-delivery") {
        return apacheLicense.forProject("https://developer.android.com/guide/playcore/feature-delivery")
    }
    if (group.startsWith("ai.djl")) return apacheLicense.forProject("https://github.com/deepjavalibrary/djl")
    return runtimeLicensePolicies
        .asSequence()
        .filter { policy ->
            policy.groupPrefixes.any { prefix -> group == prefix || group.startsWith("$prefix.") }
        }
        .maxByOrNull { policy -> policy.groupPrefixes.maxOf { it.length } }
        ?.license
}

fun nativeLicenseFor(expression: String): RuntimeLicenseInfo = when (expression) {
    "Apache-2.0" -> apacheLicense
    "Apache-2.0-with-LLVM-exception" -> llvmExceptionLicense
    "BSD-2-Clause" -> bsd2License
    "BSD-3-Clause" -> bsd3License
    "FTL" -> freetypeLicense
    "ISC" -> iscLicense
    "LGPL-2.1-or-later" -> lgpl21License
    "LGPL-3.0-or-later" -> lgpl3License
    "Libpng" -> libpngLicense
    "MIT" -> mitLicense
    else -> error("No native notice license mapping for $expression")
}

fun String.kotlinLiteral(): String = buildString {
    append('"')
    for (character in this@kotlinLiteral) {
        when (character) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> append(character)
        }
    }
    append('"')
}

fun GeneratedRuntimeNotice.toKotlin(): String = buildString {
    appendLine("        OpenSourceLicenseNotice(")
    appendLine("            name = ${name.kotlinLiteral()},")
    appendLine("            version = ${version.kotlinLiteral()},")
    appendLine("            artifact = ${artifact.kotlinLiteral()},")
    appendLine("            licenseName = ${license.licenseName.kotlinLiteral()},")
    appendLine("            licenseText = ${license.licenseText.kotlinLiteral()},")
    appendLine("            licenseUrl = ${license.licenseUrl.kotlinLiteral()},")
    appendLine("            projectUrl = ${license.projectUrl.kotlinLiteral()},")
    appendLine("            sourceOfferText = ${sourceOfferText?.kotlinLiteral() ?: "null"},")
    appendLine("            complianceNote = ${complianceNote?.kotlinLiteral() ?: "null"},")
    appendLine("        ),")
}

fun nativeProjectUrl(purl: String): String {
    val githubPath = purl.removePrefix("pkg:github/").substringBefore('@')
    return if (githubPath != purl && githubPath.contains('/')) {
        "https://github.com/$githubPath"
    } else if (purl.contains("ffmpeg")) {
        "https://ffmpeg.org/"
    } else {
        "https://developer.android.com/ndk"
    }
}

val generateRuntimeOpenSourceNotices by tasks.registering {
    group = "verification"
    description = "Generates a complete, resolved-runtime open-source notice inventory."
    val registryFile = rootProject.file("scripts/capability_registry.json")
    val generatedFile = runtimeNoticeGeneratedDir.map { it.file("RuntimeOpenSourceLicensesGenerated.kt") }
    val reportFile = layout.buildDirectory.file("reports/runtime-notices/runtime-notices.json")
    inputs.files(
        registryFile,
        rootProject.file("gradle/libs.versions.toml"),
        project.buildFile,
        project(":siglip2runtime").buildFile,
    )
    outputs.dir(runtimeNoticeGeneratedDir)
    outputs.file(reportFile)
    doLast {
        // Dynamic-feature dependencies are resolved in the feature module's
        // runtime classpath, not the base app's releaseRuntimeClasspath. Include
        // both graphs so optional native runtimes receive complete notices.
        val runtimeConfigurations = listOf(
            "app:releaseRuntimeClasspath" to configurations.getByName("releaseRuntimeClasspath"),
            "siglip2runtime:releaseRuntimeClasspath" to project(":siglip2runtime")
                .configurations.getByName("releaseRuntimeClasspath"),
        )
        val resolvedByCoordinate = linkedMapOf<String, Pair<org.gradle.api.artifacts.ModuleVersionIdentifier, MutableSet<String>>>()
        runtimeConfigurations.forEach { (origin, configuration) ->
            configuration.incoming.resolutionResult.allComponents
                .mapNotNull { component -> component.moduleVersion }
                .filterNot { module -> module.group == rootProject.name }
                .forEach { module ->
                    val key = "${module.group}:${module.name}:${module.version}"
                    val existing = resolvedByCoordinate[key]
                    if (existing == null) {
                        resolvedByCoordinate[key] = module to mutableSetOf(origin)
                    } else {
                        existing.second += origin
                    }
                }
        }
        val resolved = resolvedByCoordinate.values.map { it.first }
            .sortedWith(compareBy({ it.group }, { it.name }, { it.version }))
        val originsByCoordinate = resolvedByCoordinate.mapValues { (_, value) -> value.second.joinToString(", ") }

        val unresolvedCoordinates = resolved
            .filter { module -> runtimeLicenseFor(module.group, module.name) == null }
            .map { module -> "${module.group}:${module.name}" }
            .distinct()
        require(unresolvedCoordinates.isEmpty()) {
            "Runtime notice policy has no license mapping for coordinates: ${unresolvedCoordinates.joinToString(", ")}"
        }

        val registry = JsonSlurper().parse(registryFile) as Map<*, *>
        val registryDependencies = registry["dependencies"] as? List<*> ?: error("Capability registry has no dependencies list")
        registryDependencies.forEach { rawDependency ->
            val dependency = rawDependency as? Map<*, *> ?: error("Capability registry dependency is not an object")
            val notice = dependency["notice"] as? Map<*, *> ?: return@forEach
            val coordinate = dependency["coordinate"] as? String ?: error("Notice dependency has no coordinate")
            if (coordinate.startsWith("native:")) {
                // Vendored JNI/NDK libraries are not Maven modules and must never
                // be looked up in releaseRuntimeClasspath. Their binary hashes,
                // ABI coverage and native build manifests are verified by the
                // FFmpeg ABI pipeline; this task validates their curated notices.
                val declaredVersion = dependency["version"] as? String
                require(!declaredVersion.isNullOrBlank()) {
                    "Native notice $coordinate has no pinned version"
                }
                require(notice["licenseUrl"] is String && (notice["licenseUrl"] as String).isNotBlank()) {
                    "Native notice $coordinate has no license URL"
                }
                require(notice["projectUrl"] is String && (notice["projectUrl"] as String).isNotBlank()) {
                    "Native notice $coordinate has no project URL"
                }
                return@forEach
            }
            val coordinateParts = coordinate.split(':')
            if (coordinateParts.size == 2) {
                val resolvedModule = resolved.firstOrNull {
                    it.group == coordinateParts[0] && it.name == coordinateParts[1]
                } ?: error("Curated notice $coordinate is absent from the base/feature release runtime graphs")
                val declaredVersion = dependency["version"] as? String ?: error("Notice dependency $coordinate has no version")
                require(resolvedModule.version == declaredVersion) {
                    "Curated notice $coordinate is stale: registry=$declaredVersion resolved=${resolvedModule.version}"
                }
                require(notice["licenseUrl"] is String && (notice["licenseUrl"] as String).isNotBlank()) {
                    "Curated notice $coordinate has no license URL"
                }
            }
        }

        val runtimeNotices = resolved.map { module ->
            val coordinate = "${module.group}:${module.name}"
            GeneratedRuntimeNotice(
                name = coordinate,
                version = module.version,
                artifact = coordinate,
                license = requireNotNull(runtimeLicenseFor(module.group, module.name)),
                origin = originsByCoordinate["${module.group}:${module.name}:${module.version}"] ?: "releaseRuntimeClasspath",
            )
        }

        val notices = runtimeNotices
        val generatedText = buildString {
            appendLine("package com.directorx.editor.engine")
            appendLine()
            appendLine("// Generated from base and on-demand feature runtime classpaths; vendored native notices are maintained under LICENSES/.")
            appendLine("internal object RuntimeOpenSourceLicensesGenerated {")
            appendLine("    val notices: List<OpenSourceLicenseNotice> = listOf(")
            notices.forEach { append(it.toKotlin()) }
            appendLine("    )")
            appendLine("}")
        }
        val generatedOutput = generatedFile.get().asFile
        generatedOutput.parentFile.mkdirs()
        generatedOutput.writeText(generatedText)

        val reportEntries = notices.map { notice ->
            linkedMapOf<String, Any?>(
                "artifact" to notice.artifact,
                "name" to notice.name,
                "version" to notice.version,
                "license" to notice.license.licenseName,
                "licenseUrl" to notice.license.licenseUrl,
                "projectUrl" to notice.license.projectUrl,
                "origin" to notice.origin,
            )
        }
        val report = linkedMapOf<String, Any?>(
            "schemaVersion" to 1,
            "releaseConfiguration" to "releaseRuntimeClasspath + siglip2runtime:releaseRuntimeClasspath",
            "runtimeComponentCount" to runtimeNotices.size,
            "nativeComponentCount" to 0,
            "notices" to reportEntries,
        )
        val reportOutput = reportFile.get().asFile
        reportOutput.parentFile.mkdirs()
        reportOutput.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(report)) + "\n")
        logger.lifecycle("Runtime notice inventory generated: ${runtimeNotices.size} resolved base/feature runtime components; vendored native notices are maintained separately under Licences/Upstream")
    }
}

tasks.named("preBuild").configure {
    dependsOn(generateRuntimeOpenSourceNotices)
}

tasks.configureEach {
    if (name.contains("Kotlin") && name.contains("Compile")) {
        dependsOn(generateRuntimeOpenSourceNotices)
    }
}

tasks.withType<KotlinCompile>().configureEach {
    source(runtimeNoticeGeneratedDir.get().asFile)
}

/**
 * Minimum resolved versions for coordinates with a known applicable advisory.
 * Declared-version pins (the version catalog) do not cover transitives, which is
 * how GHSA-735f-pc8j-v9w8 reached the release graph below MediaPipe. This gate
 * reads the *resolved* graph instead.
 */
val advisoryFloors = mapOf(
    // GHSA-735f-pc8j-v9w8 — malformed-input denial of service.
    "com.google.protobuf:protobuf-javalite" to "4.27.5",
    "com.google.protobuf:protobuf-java" to "4.27.5",
)

fun compareVersions(a: String, b: String): Int {
    val left = a.split('.', '-').mapNotNull { it.toIntOrNull() }
    val right = b.split('.', '-').mapNotNull { it.toIntOrNull() }
    for (i in 0 until maxOf(left.size, right.size)) {
        val diff = (left.getOrElse(i) { 0 }).compareTo(right.getOrElse(i) { 0 })
        if (diff != 0) return diff
    }
    return 0
}

/**
 * Modules whose *resolved* version is policy, not incidental. Declared-version
 * pins in the version catalog say nothing about what conflict resolution
 * actually picked — the Kotlin stdlib resolves well past the Kotlin plugin
 * version, and that drift has to be a deliberate, recorded decision.
 */
val resolvedVersionPolicy = mapOf(
    "org.jetbrains.kotlin:kotlin-stdlib" to "2.4.10",
    "androidx.annotation:annotation" to "1.10.0",
    // Keep the base ONNX runtime and optional QNN/tokenizer split on the exact
    // versions that were reviewed together for this model integration.
    "com.microsoft.onnxruntime:onnxruntime-android" to "1.28.0",
    "com.qualcomm.qti:onnxruntime-android-qnn" to "2.7.0",
    "com.qualcomm.qti:qnn-runtime" to "2.51.0",
    "ai.djl.huggingface:tokenizers" to "0.40.0",
    "com.google.android.play:feature-delivery" to "2.1.0",
    "com.google.errorprone:error_prone_annotations" to "2.38.0",
)

val verifyResolvedAdvisoryFloors by tasks.registering {
    group = "verification"
    description = "Audits base and on-demand feature runtime graphs for advisory floors, version drift and wrapper integrity."
    val wrapperProperties = rootProject.file("gradle/wrapper/gradle-wrapper.properties")
    val sbomFile = layout.buildDirectory.file("reports/resolved-sbom/cyclonedx.json")
    inputs.files(
        wrapperProperties,
        project.buildFile,
        project(":siglip2runtime").buildFile,
        rootProject.file("gradle/libs.versions.toml"),
        rootProject.file("scripts/capability_registry.json"),
    )
    outputs.file(sbomFile)
    doLast {
        // A Play AAB contains both the base app and its on-demand dynamic
        // feature. Audit and emit an SBOM for the union, not just the base graph.
        val runtimeConfigurations = listOf(
            "app:releaseRuntimeClasspath" to configurations.getByName("releaseRuntimeClasspath"),
            "siglip2runtime:releaseRuntimeClasspath" to project(":siglip2runtime")
                .configurations.getByName("releaseRuntimeClasspath"),
        )
        val resolvedByGav = linkedMapOf<String, org.gradle.api.artifacts.ModuleVersionIdentifier>()
        runtimeConfigurations.forEach { (_, configuration) ->
            configuration.incoming.resolutionResult.allComponents
                .mapNotNull { it.moduleVersion }
                .forEach { module ->
                    resolvedByGav["${module.group}:${module.name}:${module.version}"] = module
                }
        }
        val resolved = resolvedByGav.values
            .sortedWith(compareBy({ it.group }, { it.name }, { it.version }))

        val problems = mutableListOf<String>()
        resolved.groupBy { "${it.group}:${it.name}" }
            .filterValues { modules -> modules.map { it.version }.distinct().size > 1 }
            .forEach { (coordinate, modules) ->
                problems += "$coordinate resolves to multiple versions across app/feature runtime graphs: " +
                    modules.map { it.version }.distinct().sorted().joinToString(", ")
            }

        resolved.forEach { module ->
            val coordinate = "${module.group}:${module.name}"
            advisoryFloors[coordinate]?.let { floor ->
                if (compareVersions(module.version, floor) < 0) {
                    problems += "$coordinate:${module.version} is below the advisory floor $floor"
                }
            }
            resolvedVersionPolicy[coordinate]?.let { expected ->
                if (module.version != expected) {
                    problems += "$coordinate resolved to ${module.version} but policy pins $expected; " +
                        "update resolvedVersionPolicy deliberately or fix the drift"
                }
            }
        }

        resolvedVersionPolicy.keys.forEach { coordinate ->
            val present = resolved.any { "${it.group}:${it.name}" == coordinate }
            if (!present) {
                problems += "$coordinate is pinned by resolvedVersionPolicy but is absent from the release graph"
            }
        }

        // The wrapper download is the first supply-chain step of any build, and
        // it runs before every other gate here.
        val wrapperText = if (wrapperProperties.isFile) wrapperProperties.readText() else ""
        val wrapperSha = Regex("""distributionSha256Sum=([0-9a-fA-F]{64})""").find(wrapperText)
        if (wrapperSha == null) {
            problems += "gradle/wrapper/gradle-wrapper.properties is missing a 64-hex distributionSha256Sum"
        }

        // Deterministic resolved SBOM: sorted, no timestamps, so two clean
        // builds of the same commit produce byte-identical output.
        val components = resolved.joinToString(",\n") { module ->
            """    {
      "type": "library",
      "group": "${module.group}",
      "name": "${module.name}",
      "version": "${module.version}",
      "purl": "pkg:maven/${module.group}/${module.name}@${module.version}"
    }"""
        }
        val output = sbomFile.get().asFile
        output.parentFile.mkdirs()
        output.writeText(
            """{
  "bomFormat": "CycloneDX",
  "specVersion": "1.5",
  "metadata": {
    "component": {
      "type": "application",
      "name": "directorx",
      "version": "${android.defaultConfig.versionName}"
    }
  },
  "components": [
$components
  ]
}
"""
        )

        require(problems.isEmpty()) {
            "Resolved dependency graph failed the supply-chain gate:\n" + problems.joinToString("\n")
        }
        logger.lifecycle("Resolved SBOM written to ${output.relativeTo(rootProject.projectDir)} (${resolved.size} components)")
    }
}

verifyResolvedAdvisoryFloors.configure {
    dependsOn(generateRuntimeOpenSourceNotices)
}

// The public-claim and repository-contract tests read files that live outside any
// compiled source set: the README, the version catalog, the Fastlane listing copy,
// the wrapper pin. Gradle cannot infer those as task inputs, so editing one left the
// test task UP-TO-DATE and the assertion silently never ran -- a claim validator that
// cannot fail. Declare them so a change to public copy re-runs the checks that police it.
// The signing identity is not a build detail: it is the only thing that lets an
// installed user receive an update. Losing or changing it is unrecoverable for
// them, so the release lane proves the resolved key before it produces anything.
val verifyReleaseSigningIdentity = tasks.register("verifyReleaseSigningIdentity") {
    group = "verification"
    description = "Fail the release build unless the signing key matches the published certificate."
    val identityFile = file("release-signing-identity.json")
    inputs.file(identityFile)
    val signing = android.signingConfigs.getByName("release")
    val storeFile = signing.storeFile
    val storePassword = signing.storePassword
    val keyAlias = signing.keyAlias
    val keyPassword = signing.keyPassword
    doFirst {
        val expected = Regex("\"certificateSha256\"\\s*:\\s*\"([0-9a-fA-F]+)\"")
            .find(identityFile.readText())
            ?.groupValues?.get(1)
            ?.lowercase()
            ?: throw GradleException(
                "release-signing-identity.json has no certificateSha256. " +
                    "Restore it from a published release's .signing-cert-sha256 sidecar."
            )

        if (storeFile == null || !storeFile.exists()) {
            throw GradleException(
                "No release keystore resolved. Create keystore.properties (gitignored) with " +
                    "storeFile/storePassword/keyAlias/keyPassword, or export DIRECTORX_STORE_FILE, " +
                    "DIRECTORX_STORE_PASSWORD, DIRECTORX_KEY_ALIAS and DIRECTORX_KEY_PASSWORD. " +
                    "The release build no longer falls back to the debug key: a release signed " +
                    "with a different certificate cannot update any existing install."
            )
        }

        val keyStore = KeyStore.getInstance("PKCS12")
        storeFile.inputStream().use { stream -> keyStore.load(stream, storePassword?.toCharArray()) }
        val alias = keyAlias ?: throw GradleException("keystore.properties defines no keyAlias.")
        val privateKeyPassword = keyPassword
            ?: throw GradleException("No private-key password resolved for release signing.")
        try {
            val privateKey = keyStore.getKey(alias, privateKeyPassword.toCharArray())
            if (privateKey !is java.security.PrivateKey) {
                throw GradleException("Alias '$alias' does not contain a recoverable private key.")
            }
        } catch (error: Exception) {
            throw GradleException(
                "Could not unlock the private key for alias '$alias'. Check DIRECTORX_KEY_PASSWORD; " +
                    "the keystore password and private-key password are separate settings.",
                error
            )
        }
        val certificate = keyStore.getCertificate(alias)
            ?: throw GradleException("Alias '$alias' is not present in ${storeFile.name}.")
        val actual = MessageDigest.getInstance("SHA-256")
            .digest(certificate.encoded)
            .joinToString("") { byte -> "%02x".format(byte) }

        if (actual != expected) {
            throw GradleException(
                "Release signing certificate mismatch.\n" +
                    "  expected: $expected (pinned Director X release signing identity)\n" +
                    "  resolved: $actual (alias '$alias' in ${storeFile.name})\n" +
                    "Signing with this key would strand every installed user, because Android " +
                    "refuses an in-place update across a certificate change and Director X's " +
                    "projects live in app-private storage. Point keystore.properties at the " +
                    "correct keystore, or -- if the break is deliberate -- update " +
                    "release-signing-identity.json and document the clean-install migration."
            )
        }
        logger.lifecycle("Release signing identity verified: $actual")
    }
}

/**
 * CI's release-variant smoke build is intentionally signed with an ephemeral,
 * non-publishable key. It must never be accepted as the production upload key.
 * This verifier is deliberately narrow: it only accepts the dedicated runner
 * file/alias and proves that the key is usable but NOT the pinned production key.
 */
val ciReleaseSmokeRequested = providers.gradleProperty("directorx.ciReleaseSmoke").orNull == "true"
val ciReleaseSmokeRequestedTasks = gradle.startParameter.taskNames.toList()

val verifyCiReleaseSmokeSigningIdentity = tasks.register("verifyCiReleaseSmokeSigningIdentity") {
    group = "verification"
    description = "Validate the isolated, non-publishable CI release-smoke signing key."
    val identityFile = file("release-signing-identity.json")
    inputs.file(identityFile)
    val signing = android.signingConfigs.getByName("release")
    val storeFile = signing.storeFile
    val storePassword = signing.storePassword
    val keyAlias = signing.keyAlias
    val keyPassword = signing.keyPassword
    doLast {
        val eventName = System.getenv("GITHUB_EVENT_NAME")
        val trustedGradleRefreshDispatch =
            eventName == "workflow_dispatch" &&
                System.getenv("GITHUB_ACTOR") == "github-actions[bot]" &&
                System.getenv("DIRECTORX_TRUSTED_GRADLE_REFRESH_DISPATCH") == "true"
        val allowedTrigger = eventName == "push" || trustedGradleRefreshDispatch
        if (System.getenv("CI") != "true" ||
            System.getenv("GITHUB_WORKFLOW") != "Director X | Code Quality" ||
            System.getenv("GITHUB_REF") != "refs/heads/Alpha" ||
            !allowedTrigger ||
            !ciReleaseSmokeRequested) {
            throw GradleException("CI release-smoke signing is restricted to Alpha pushes or the trusted bot dispatch from Gradle verification refresh.")
        }
        if (ciReleaseSmokeRequestedTasks.size != 1 || ciReleaseSmokeRequestedTasks.single().substringAfterLast(':') != "bundleRelease") {
            throw GradleException("CI smoke signing is restricted to exactly one :app:bundleRelease task; publishing/upload tasks are forbidden.")
        }
        if (storeFile == null || !storeFile.isFile ||
            storeFile.name != "directorx-ci-release-smoke.p12" ||
            keyAlias != "directorx-ci-smoke" ||
            storePassword != "ci-smoke-only" || keyPassword != "ci-smoke-only") {
            throw GradleException("CI smoke build did not resolve the expected isolated temporary keystore and alias.")
        }
        val expected = Regex("\"certificateSha256\"\\s*:\\s*\"([0-9a-fA-F]+)\"")
            .find(identityFile.readText())?.groupValues?.get(1)?.lowercase()
            ?: throw GradleException("Pinned production signing fingerprint is missing.")
        val keyStore = KeyStore.getInstance("PKCS12")
        storeFile.inputStream().use { stream -> keyStore.load(stream, storePassword!!.toCharArray()) }
        val privateKey = try {
            keyStore.getKey(keyAlias!!, keyPassword!!.toCharArray())
        } catch (error: Exception) {
            throw GradleException("Unable to unlock the temporary CI smoke private key.", error)
        }
        if (privateKey !is java.security.PrivateKey) {
            throw GradleException("Temporary CI smoke alias does not contain a private key.")
        }
        val certificate = keyStore.getCertificate(keyAlias!!)
            ?: throw GradleException("Temporary CI smoke certificate is missing.")
        val actual = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
            .joinToString("") { byte -> "%02x".format(byte) }
        if (actual == expected) {
            throw GradleException("The CI smoke key unexpectedly matches the pinned production identity; refusing to treat it as an isolated smoke key.")
        }
        logger.lifecycle("Isolated CI smoke signing key validated (non-production fingerprint; not publishable).")
    }
}

tasks.configureEach {
    if (name == "preReleaseBuild") {
        if (ciReleaseSmokeRequested) {
            dependsOn(verifyCiReleaseSmokeSigningIdentity)
        } else {
            dependsOn(verifyReleaseSigningIdentity)
        }
    }
}

tasks.withType<Test>().configureEach {
    dependsOn(prepareRobolectricAndroidAll)
    systemProperty("robolectric.dependency.dir", robolectricPreinstrumentedDir.get().asFile.absolutePath)
    listOf(
        "README.md",
        "LICENSE",
        "docs/models.md",
        "scripts/capability_registry.json",
        "scripts/package_identity.json",
        "gradle/libs.versions.toml",
        "gradle/wrapper/gradle-wrapper.properties",
        "fastlane/metadata/android/en-US/full_description.txt",
        "fastlane/metadata/android/es-ES/full_description.txt",
    ).forEach { relative ->
        val declared = rootProject.file(relative)
        if (declared.isFile) {
            inputs.file(declared)
                .withPropertyName("publicSurface_" + relative.replace('/', '_').replace('.', '_'))
                .withPathSensitivity(PathSensitivity.RELATIVE)
        }
    }
}

tasks.configureEach {
    if (name == "preReleaseBuild") {
        dependsOn(verifyResolvedAdvisoryFloors)
    }
}

// Workaround: VMware HGFS cannot delete files whose names contain '$' via standard
// Java/Windows APIs (ERROR_INVALID_NAME). Ensure output dirs exist before AGP tasks
// that call FileUtils.deleteDirectoryContents (which asserts isDirectory).
tasks.configureEach {
    if (name.contains("ClassesWithAsm") || name.contains("dexBuilder")) {
        doFirst {
            outputs.files.forEach { output ->
                val targetDir = if (output.extension.isNotEmpty()) output.parentFile else output
                targetDir?.mkdirs()
            }
        }
    }
}

tasks.named("preBuild").configure { dependsOn(prepareBundledModelAssets) }

dependencies {
    implementation(libs.play.feature.delivery)
    constraints {
        // MediaPipe Tasks Vision still resolves protobuf-javalite 4.26.1, which
        // carries GHSA-735f-pc8j-v9w8 (unbounded recursion on malformed input -> DoS).
        // 4.27.5 is the first fixed release on the 4.27 line and stays gencode-compatible
        // with MediaPipe's 4.26 generated classes (runtime may lead gencode within v4).
        implementation(libs.protobuf.javalite) {
            because("GHSA-735f-pc8j-v9w8: protobuf-javalite < 4.27.5 is vulnerable to a malformed-input DoS")
        }

        // Keep the base app and optional SigLIP2 feature on one shared runtime
        // annotation version; duplicate classes across Play splits are not safe.
        implementation("com.google.errorprone:error_prone_annotations:2.38.0") {
            because("Align app and SigLIP2 dynamic-feature runtime graphs")
        }
    }

    // Room 2.8.4's migration bundle serializers are generated against 1.8.1.
    // Lifecycle otherwise constrains Android tests to 1.7.3, which crashes
    // MigrationTestHelper before migrations can run (AbstractMethodError).
    implementation(platform("org.jetbrains.kotlinx:kotlinx-serialization-bom:1.8.1"))

    // Google Play subscriptions and Firebase entitlement backend.
    implementation(libs.billing)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.functions)
    implementation(libs.firebase.appcheck)
    releaseImplementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)
    add("streamingImplementation", libs.firebase.appcheck.debug)
    add("qaImplementation", libs.firebase.appcheck.debug)

    // Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.window)
    implementation(libs.kotlinx.coroutines.android)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Lifecycle
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Hilt DI
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // Media3 (ExoPlayer + Transformer + Effect)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)
    implementation(libs.media3.effect.lottie)
    implementation(libs.media3.common)
    implementation(libs.media3.ui)
    implementation(libs.media3.muxer)

    // Room
    implementation(libs.androidx.room3.runtime)
    implementation(libs.androidx.sqlite.framework)
    ksp(libs.androidx.room3.compiler)

    // DataStore
    implementation(libs.androidx.datastore.preferences)

    // WorkManager + Hilt integration
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.hilt.work)
    ksp(libs.hilt.work.compiler)
    implementation(libs.androidx.profileinstaller)

    // Image loading
    implementation(libs.coil.compose)
    implementation(libs.coil.video)

    // ONNX Runtime (Whisper speech-to-text)
    implementation(libs.onnxruntime.android)
    implementation(libs.tensorflow.lite)
    implementation(libs.sherpa.onnx.android)

    // MediaPipe (selfie segmentation for BG removal)
    implementation(libs.mediapipe.tasks.vision)

    // Tier 2: Lottie animated titles
    implementation(libs.lottie.compose)


    // Tier A.2 / R6.6: DeepFilterNet Android noise reduction
    implementation(libs.android.deepfilternet)

    // Tier 4: OkHttp (cloud inpainting API)
    implementation(libs.okhttp)

    debugImplementation(libs.androidx.compose.ui.test.manifest)
    add("qaImplementation", libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit4)
    testImplementation(libs.org.json)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    // Robolectric Compose gesture APIs are consumed directly by JVM visual tests.
    testImplementation("androidx.compose.ui:ui-test")
    testImplementation(libs.androidx.compose.ui.test.junit4.accessibility)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.roborazzi.core)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4.accessibility)
    androidTestImplementation(libs.androidx.room3.testing)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso.core)

    baselineProfile(project(":baselineprofile"))
}

baselineProfile {
    automaticGenerationDuringBuild = false
}

// The screenshot lane intentionally uses the QA unit-test runtime: it contains the
// same generated resources and Hilt graph as the normal JVM gate, while filtering to
// the small visual verification class. Keeping record/compare/verify as explicit
// tasks makes the golden update operation reviewable and prevents a plain unit-test
// invocation from writing binary artifacts.
afterEvaluate {
    val qaUnitTestTask = tasks.named<Test>("testQaUnitTest")
    val visualGoldenDirectory = layout.projectDirectory.dir("src/test/screenshots").asFile
    val visualComparisonDirectory = layout.buildDirectory.dir("outputs/roborazzi-comparison")
    val visualResultDirectory = layout.buildDirectory.dir("test-results/roborazzi")

    fun registerJvmVisualVerificationTask(
        name: String,
        roborazziProperty: String,
    ) = tasks.register<Test>(name) {
        group = "verification"
        description = "Run the JVM visual and accessibility verification lane in $roborazziProperty mode."
        dependsOn(
            "compileQaUnitTestKotlin",
            "compileQaUnitTestJavaWithJavac",
            "processQaUnitTestJavaRes",
            "transformQaUnitTestClassesWithAsm",
        )
        testClassesDirs = qaUnitTestTask.get().testClassesDirs
        classpath = qaUnitTestTask.get().classpath
        useJUnit()
        include("**/JvmVisualVerificationTest.class")
        include("**/JvmAccessibilityFailureContractTest.class")
        maxParallelForks = 1
        outputs.upToDateWhen { false }
        systemProperty("clearcut.visual.capture", "true")
        systemProperty("roborazzi.test.$roborazziProperty", "true")
        systemProperty("roborazzi.output.dir", visualGoldenDirectory.absolutePath)
        systemProperty("roborazzi.compare.output.dir", visualComparisonDirectory.get().asFile.absolutePath)
        systemProperty("roborazzi.result.dir", visualResultDirectory.get().asFile.absolutePath)
    }

    registerJvmVisualVerificationTask("recordJvmVisualVerification", "record")
    registerJvmVisualVerificationTask("compareJvmVisualVerification", "compare")
    registerJvmVisualVerificationTask("verifyJvmVisualVerification", "verify")
}

/**
 * Resolve every artifact on the QA runtime classpath without compiling or packaging.
 * Used by the dependency-verification refresh workflow so checksums are generated
 * from the exact downloaded bytes rather than metadata-only dependency reports.
 */
tasks.register("resolveQaRuntimeArtifactsForVerification") {
    group = "verification"
    doLast {
        val resolved = configurations.getByName("qaRuntimeClasspath").resolve()
        check(resolved.isNotEmpty()) { "QA runtime classpath resolved no artifacts" }
        logger.lifecycle("Resolved ${resolved.size} QA runtime artifacts for SHA-256 verification.")
    }
}
