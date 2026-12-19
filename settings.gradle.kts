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
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Kamereon Browser"
include(":app")
include(":app:ui")
include(":data:api")
include(":data:impl")
include(":signin:api", ":signin:impl")
include(":car:api", ":car:impl")
include(":charge:api", ":charge:impl")
include(":climate:api", ":climate:impl")
include(":inspector:api", ":inspector:impl")
