import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }

hilt { enableAggregatingTask = true }

android {
    namespace = "dev.davwheat.kamereonbrowser.inspector.impl"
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
    implementation(project(":inspector:api"))
    implementation(project(":data:api"))
    implementation(project(":app:ui"))

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.lifecycleViewmodelCompose)
    implementation(libs.androidx.hilt.navigationCompose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.dagger.hilt.android)
    ksp(libs.dagger.hilt.compiler)

    testImplementation(libs.junit)
}
