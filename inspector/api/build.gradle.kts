plugins {
    alias(libs.plugins.kamereon.kmp.compose)
}

kotlin {
    androidLibrary { namespace = "dev.davwheat.kamereonbrowser.inspector.api" }

    sourceSets {
        commonMain.dependencies {
            api(project(":data:api"))
        }
    }
}
