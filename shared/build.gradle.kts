import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    alias(libs.plugins.kamereon.kmp.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.metro)
}

kotlin {
    androidLibrary { namespace = "dev.davwheat.kamereonbrowser.shared" }

    targets.withType<KotlinNativeTarget>().configureEach {
        binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":data:api"))
            implementation(project(":data:impl"))
            // Each car group's module contributes its gateway to the graphs here, so the graphs see every group.
            implementation(project(":providers:nissan"))
            implementation(project(":providers:renault"))
            implementation(project(":providers:hyundai"))
            implementation(project(":providers:demo"))
            implementation(project(":app:ui"))
            implementation(project(":signin:api"))
            implementation(project(":signin:impl"))
            implementation(project(":car:api"))
            implementation(project(":car:impl"))
            implementation(project(":charge:api"))
            implementation(project(":charge:impl"))
            implementation(project(":climate:api"))
            implementation(project(":climate:impl"))
            implementation(project(":inspector:api"))
            implementation(project(":inspector:impl"))

            implementation(libs.compose.components.resources)
            implementation(libs.jb.lifecycle.runtime.compose)
            implementation(libs.jb.lifecycle.viewmodel.compose)
            implementation(libs.jb.lifecycle.viewmodel.navigation3)
            implementation(libs.jb.navigation3.ui)
            api(libs.metrox.viewmodel)
            implementation(libs.metrox.viewmodel.compose)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.coil.network.ktor3)
        }

        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

dependencies {
    "androidRuntimeClasspath"(libs.compose.ui.tooling)
}

compose.resources {
    publicResClass = false
    packageOfResClass = "dev.davwheat.kamereonbrowser.shared.resources"
    generateResClass = always
}
