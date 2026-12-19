plugins {
    alias(libs.plugins.kamereon.kmp.library)
    alias(libs.plugins.metro)
}

kotlin {
    androidLibrary { namespace = "dev.davwheat.kamereonbrowser.providers.net" }

    sourceSets {
        commonMain.dependencies {
            api(project(":providers:api"))
            // The app graph in :shared wires these types, so its compilation has to see them.
            api(libs.ktor.client.core)
            api(libs.kotlinx.serialization.json)

            implementation(libs.kotlinx.datetime)
        }

        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.okhttp)
        }

        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }

        commonTest.dependencies {
            implementation(project(":providers:testing"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
