plugins {
    alias(libs.plugins.android.dynamic.feature)
}

android {
    namespace = "com.directorx.editor.siglip2runtime"
    compileSdk = 37
    defaultConfig { minSdk = 31 }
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
    implementation(project(":app"))
    compileOnly(libs.onnxruntime.android)
    implementation(libs.qualcomm.qnn.ep) {
        exclude(group = "com.microsoft.onnxruntime", module = "onnxruntime-android")
    }
    implementation(libs.qualcomm.qnn.runtime)
    implementation(libs.djl.huggingface.tokenizers)
    runtimeOnly(libs.djl.android.tokenizer.native)
}
