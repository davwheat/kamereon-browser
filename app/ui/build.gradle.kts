plugins {
    alias(libs.plugins.kamereon.kmp.compose)
}

kotlin {
    androidLibrary { namespace = "dev.davwheat.kamereonbrowser.ui" }

    sourceSets {
        commonMain.dependencies {
            api(project(":data:api"))
            api(libs.compose.material3)
            api(libs.compose.ui)
            api(libs.compose.foundation)
            api(libs.compose.animation)
            api(libs.compose.ui.tooling.preview)
            api(libs.compose.components.resources)
            api(libs.androidx.graphics.shapes)
            api(libs.kotlinx.datetime)
        }
    }
}

dependencies {
    "androidRuntimeClasspath"(libs.compose.ui.tooling)
}

compose.resources {
    publicResClass = true
    packageOfResClass = "dev.davwheat.kamereonbrowser.ui.resources"
    generateResClass = always
}
