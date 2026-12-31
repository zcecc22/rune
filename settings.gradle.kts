pluginManagement {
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

// No toolchain provisioning here on purpose: Gradle runs on whatever JVM launches it, and the module
// pins its own source/target compatibility. A build that fetches its own JDK can't be reproduced offline.

rootProject.name = "Rune"
include(":app")
