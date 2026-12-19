plugins {
    id("kamereon.kmp.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

private val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

kotlin {
    androidLibrary {
        androidResources { enable = true }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.findLibrary("compose-runtime").get())
        }
    }
}
