plugins {
    alias(libs.plugins.kamereon.kmp.library)
    alias(libs.plugins.metro)
}

kotlin {
    androidLibrary { namespace = "dev.davwheat.kamereonbrowser.providers.demo" }

    sourceSets {
        commonMain.dependencies {
            // The app graph in :shared wires these types, so its compilation has to see them.
            api(project(":providers:api"))
            api(project(":providers:net"))
            // The demo answers in Nissan's wire format and reads its answers back with Nissan's parsers.
            implementation(project(":providers:nissan"))
        }

        commonTest.dependencies {
            implementation(project(":providers:testing"))
        }
    }
}

// Lets the internal demo factory contribute its public binding to the app graph in another module.
metro { generateContributionProviders.set(true) }
