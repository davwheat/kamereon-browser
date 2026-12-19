plugins {
    alias(libs.plugins.kamereon.kmp.compose)
    alias(libs.plugins.metro)
}

kotlin {
    androidLibrary { namespace = "dev.davwheat.kamereonbrowser.climate.impl" }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":climate:api"))
            implementation(project(":data:api"))
            implementation(project(":app:ui"))
            implementation(libs.jb.lifecycle.runtime.compose)
            implementation(libs.jb.lifecycle.viewmodel.compose)
            implementation(libs.jb.lifecycle.viewmodel.savedstate)
            implementation(libs.metrox.viewmodel)
            implementation(libs.metrox.viewmodel.compose)
        }
    }
}

dependencies {
    "androidRuntimeClasspath"(libs.compose.ui.tooling)
}

compose.resources {
    publicResClass = false
    packageOfResClass = "dev.davwheat.kamereonbrowser.climate.impl.resources"
    generateResClass = always
}
