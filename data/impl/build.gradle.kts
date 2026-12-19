plugins {
    alias(libs.plugins.kamereon.kmp.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.metro)
}

kotlin {
    androidLibrary { namespace = "dev.davwheat.kamereonbrowser.data.impl" }

    sourceSets {
        commonMain.dependencies {
            api(project(":data:api"))

            implementation(libs.kotlinx.serialization.json)
            // The app graph in :shared wires these types, so its compilation has to see them.
            api(project(":providers:api"))
            api(project(":providers:net"))
            api(libs.okio)
            api(libs.androidx.datastore.preferences.core)
        }

        androidMain.dependencies {
            implementation(libs.kotlinx.coroutines.android)
        }

        commonTest.dependencies {
            implementation(project(":providers:testing"))
        }
    }
}

// Lets the internal implementations contribute their public bindings to the app graph in another module.
metro { generateContributionProviders.set(true) }
