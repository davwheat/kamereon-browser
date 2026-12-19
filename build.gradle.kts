plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}

extra["appCompileSdk"] = 37
extra["appCompileSdkMinor"] = 2

subprojects {
    // Dagger's bundled kotlin-metadata-jvm can't read Kotlin 2.5 metadata.
    configurations.configureEach {
        resolutionStrategy.force(rootProject.libs.kotlin.metadata.jvm)
    }
}
