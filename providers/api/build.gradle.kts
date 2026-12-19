plugins {
    alias(libs.plugins.kamereon.kmp.library)
    alias(libs.plugins.metro)
}

kotlin {
    androidLibrary { namespace = "dev.davwheat.kamereonbrowser.providers.api" }

    sourceSets {
        commonMain.dependencies {
            api(project(":data:api"))

            implementation(libs.kotlinx.serialization.json)
        }
    }
}
