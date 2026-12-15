pluginManagement {
    // Resolve Compose Compiler through the official plugin marker published by
    // the Kotlin team on the Gradle Plugin Portal. The implementation module is
    // then resolved through its declared repositories.
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Director X"
include(":app")
include(":baselineprofile")
