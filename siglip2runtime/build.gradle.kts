import java.io.File
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

plugins {
    alias(libs.plugins.android.dynamic.feature)
}

private val DJL_TOKENIZER_NATIVE_URL =
    "https://publish.djl.ai/tokenizers/0.21.0/jnilib/0.40.0/android/arm64-v8a/libdjl_tokenizer.so"
private val DJL_TOKENIZER_NATIVE_SHA256 =
    "29bb4ada4a41709c42a7923cbd93096e7930763ed05bda0f3fe4cafecee4134e"
private val DJL_TOKENIZER_NATIVE_BYTES = 11_372_176L

abstract class PrepareDjlTokenizerNativeTask : DefaultTask() {
    @get:Input
    abstract val sourceUrl: Property<String>

    @get:Input
    abstract val expectedSha256: Property<String>

    @get:Input
    abstract val expectedBytes: Property<Long>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun prepare() {
        val output = outputDirectory.file("arm64-v8a/libdjl_tokenizer.so").get().asFile
        output.parentFile.mkdirs()

        fun verify(data: ByteArray) {
            require(data.size.toLong() == expectedBytes.get()) {
                "DJL tokenizer native library size mismatch: expected " + expectedBytes.get() + ", got " + data.size
            }
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(data)
                .joinToString("") { "%02x".format(it) }
            require(digest == expectedSha256.get()) {
                "DJL tokenizer native library SHA-256 mismatch: " + digest
            }
            require(
                data.size >= 64 &&
                    data[0] == 0x7f.toByte() &&
                    data[1] == 'E'.code.toByte() &&
                    data[2] == 'L'.code.toByte() &&
                    data[3] == 'F'.code.toByte() &&
                    data[4] == 2.toByte() &&
                    data[5] == 1.toByte()
            ) { "DJL tokenizer must be a little-endian ELF64 library" }

            val elf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            require((elf.getShort(18).toInt() and 0xffff) == 183) {
                "DJL tokenizer native library is not AArch64"
            }
            val phoff = elf.getLong(32)
            val phentsize = elf.getShort(54).toInt() and 0xffff
            val phnum = elf.getShort(56).toInt() and 0xffff
            require(phoff >= 0L && phentsize >= 56 && phoff + phentsize.toLong() * phnum <= data.size) {
                "DJL tokenizer ELF program-header table is malformed"
            }
            val alignments = mutableListOf<Long>()
            repeat(phnum) { index ->
                val base = Math.toIntExact(phoff + index.toLong() * phentsize)
                if (elf.getInt(base) == 1) {
                    val fileOffset = elf.getLong(base + 8)
                    val virtualAddress = elf.getLong(base + 16)
                    val alignment = elf.getLong(base + 48)
                    require(alignment >= 16_384L && (virtualAddress - fileOffset) % alignment == 0L) {
                        "DJL tokenizer has a malformed or sub-16 KB PT_LOAD segment"
                    }
                    alignments += alignment
                }
            }
            require(alignments == listOf(16_384L, 16_384L, 16_384L, 16_384L)) {
                "Unexpected DJL tokenizer PT_LOAD alignment contract: " + alignments
            }
        }

        val cached = if (output.isFile) runCatching { output.readBytes().also(::verify) }.isSuccess else false
        if (!cached) {
            val temporary = File(output.parentFile, output.name + ".part")
            temporary.delete()
            URI.create(sourceUrl.get()).toURL().openConnection().apply {
                connectTimeout = 30_000
                readTimeout = 120_000
                setRequestProperty("User-Agent", "Director-X-DJL-Tokenizer/1.0")
            }.getInputStream().use { input ->
                temporary.outputStream().buffered().use { sink -> input.copyTo(sink) }
            }
            try {
                verify(temporary.readBytes())
                Files.move(temporary.toPath(), output.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } finally {
                temporary.delete()
            }
        }
    }
}

android {
    namespace = "com.directorx.editor.siglip2runtime"
    compileSdk = 37
    defaultConfig {
        minSdk = 31
        // Keep the dynamic feature's native ABI matrix identical to :app.
        // The portable UINT16 bridge is built for every ABI; Qualcomm/DJL native
        // payloads are present only for ARM64 and are used only on supported devices.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64") }
        // Match the four-ABI base application for Play dynamic-feature validation.
        // Qualcomm QNN and the pinned DJL tokenizer are used only on supported
        // ARM64 devices; the portable bridge is built for every base ABI.
        externalNativeBuild {
            cmake { cppFlags += "-std=c++17" }
        }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
    buildTypes {
        create("qa") {
            initWith(getByName("debug"))
            matchingFallbacks += listOf("debug")
        }
        create("streaming") {
            initWith(getByName("debug"))
            matchingFallbacks += listOf("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

}

androidComponents {
    onVariants { variant ->
        val taskName = "prepare" + variant.name.replaceFirstChar { it.uppercase() } + "DjlTokenizerNative"
        val prepareTask = tasks.register<PrepareDjlTokenizerNativeTask>(taskName) {
            sourceUrl.set(DJL_TOKENIZER_NATIVE_URL)
            expectedSha256.set(DJL_TOKENIZER_NATIVE_SHA256)
            expectedBytes.set(DJL_TOKENIZER_NATIVE_BYTES)
        }
        variant.sources.jniLibs?.addGeneratedSourceDirectory(
            prepareTask,
            PrepareDjlTokenizerNativeTask::outputDirectory
        )
    }
}

dependencies {
    constraints {
        implementation("com.google.errorprone:error_prone_annotations:2.38.0") {
            because("Keep app and SigLIP2 Play split runtime graphs aligned")
        }
    }
    implementation(project(":app"))
    implementation(libs.androidx.annotation)
    compileOnly(libs.onnxruntime.android)
    implementation(libs.qualcomm.qnn.ep) {
        exclude(group = "com.microsoft.onnxruntime", module = "onnxruntime-android")
    }
    implementation(libs.qualcomm.qnn.runtime)
    implementation(libs.djl.huggingface.tokenizers)
}

