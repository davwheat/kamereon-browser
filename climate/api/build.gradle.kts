plugins {
    alias(libs.plugins.kamereon.kmp.compose)
}

kotlin {
    androidLibrary { namespace = "dev.davwheat.kamereonbrowser.climate.api" }

    sourceSets {
        commonMain.dependencies {
            api(project(":data:api"))
        }
    }
}
