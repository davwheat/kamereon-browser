plugins {
    alias(libs.plugins.kamereon.kmp.compose)
    alias(libs.plugins.metro)
}

kotlin {
    androidLibrary { namespace = "dev.davwheat.kamereonbrowser.car.impl" }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":car:api"))
            implementation(project(":data:api"))
            implementation(project(":app:ui"))
            implementation(libs.jb.lifecycle.runtime.compose)
            implementation(libs.jb.lifecycle.viewmodel.compose)
            implementation(libs.metrox.viewmodel)
            implementation(libs.metrox.viewmodel.compose)
            implementation(libs.coil.compose)
        }
    }
}

dependencies {
    "androidRuntimeClasspath"(libs.compose.ui.tooling)
}

compose.resources {
    publicResClass = false
    packageOfResClass = "dev.davwheat.kamereonbrowser.car.impl.resources"
    generateResClass = always
}

// Lets the internal view model contribute to the app graph in another module.
metro { generateContributionProviders.set(true) }
