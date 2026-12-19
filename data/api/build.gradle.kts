plugins {
    alias(libs.plugins.kamereon.kmp.library)
}

kotlin {
    androidLibrary { namespace = "dev.davwheat.kamereonbrowser.data.api" }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
        }
    }
}
