import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val releaseKeystore = providers.environmentVariable("ANDROID_KEYSTORE_FILE")

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }

android {
    namespace = "dev.davwheat.kamereonbrowser"
    compileSdk {
        version =
            release(rootProject.extra["appCompileSdk"] as Int) {
                minorApiLevel = rootProject.extra["appCompileSdkMinor"] as Int
            }
    }

    defaultConfig {
        applicationId = "dev.davwheat.kamereonbrowser"
        minSdk = 26
        targetSdk = 37
        versionCode = providers.gradleProperty("app.versionCode").map(String::toInt).getOrElse(1)
        versionName = providers.gradleProperty("app.versionName").getOrElse("1.0")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseKeystore.isPresent) {
            create("release") {
                val password = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").get()
                storeFile = file(releaseKeystore.get())
                storePassword = password
                keyAlias = "upload"
                keyPassword = password
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.runtime)
    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.compose.ui.tooling)
}
