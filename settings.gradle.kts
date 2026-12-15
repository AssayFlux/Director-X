pluginManagement {
    // Kotlin 2.4.x's Compose plugin marker has intermittently been absent from
    // clean-runner plugin-marker caches. Resolve the official implementation
    // module directly while retaining the requested version from the catalog.
    // This is the documented marker-to-module mapping, not a version fallback.
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "org.jetbrains.kotlin.plugin.compose") {
                useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${requested.version}")
            }
        }
    }
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        // Google-hosted Maven Central mirror reduces transient Central 429s
        // on clean CI runners; Maven Central and the Plugin Portal remain fallbacks.
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") }
        mavenCentral()
    }
}

rootProject.name = "Director X"
include(":app")
include(":baselineprofile")
