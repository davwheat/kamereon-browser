plugins {
    alias(libs.plugins.kamereon.kmp.compose)
}

kotlin {
    androidLibrary { namespace = "dev.davwheat.kamereonbrowser.signin.api" }

    sourceSets {
        commonMain.dependencies {
            api(project(":data:api"))
        }
    }
}
