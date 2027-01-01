plugins {
    alias(libs.plugins.android.dynamic.feature)
}

android {
    namespace = "com.directorx.editor.siglip2runtime"
    compileSdk = 37
    defaultConfig {
        minSdk = 31
        // QNN HTP is an ARM64-only runtime; do not package unsupported tokenizer stubs.
        ndk {
            abiFilters += "arm64-v8a"
        }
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
    runtimeOnly(libs.djl.android.tokenizer.native)
}
