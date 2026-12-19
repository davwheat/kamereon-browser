plugins {
    alias(libs.plugins.kamereon.kmp.library)
    alias(libs.plugins.metro)
}

kotlin {
    androidLibrary { namespace = "dev.davwheat.kamereonbrowser.providers.nissan" }

    sourceSets {
        commonMain.dependencies {
            // The app graph in :shared wires these types, so its compilation has to see them.
            api(project(":providers:api"))
            api(project(":providers:net"))

            implementation(libs.ksoup)
            implementation(libs.okio)
        }

        commonTest.dependencies {
            implementation(project(":providers:testing"))
        }

        getByName("androidHostTest").dependencies {
            implementation(libs.okhttp.mockwebserver)
        }
    }
}

// Lets the internal gateway contribute its public binding to the app graph in another module.
metro { generateContributionProviders.set(true) }
