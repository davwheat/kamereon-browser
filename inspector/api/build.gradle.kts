import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }

android {
    namespace = "dev.davwheat.kamereonbrowser.inspector.api"
    compileSdk {
        version =
            release(rootProject.extra["appCompileSdk"] as Int) {
                minorApiLevel = rootProject.extra["appCompileSdkMinor"] as Int
            }
    }

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }
}

dependencies {
    api(project(":data:api"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.runtime)
}
