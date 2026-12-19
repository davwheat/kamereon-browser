plugins {
    alias(libs.plugins.kamereon.kmp.library)
}

// Test support that every provider module's tests share: a MockEngine server, a clock, and an HttpTransport over them.
kotlin {
    androidLibrary { namespace = "dev.davwheat.kamereonbrowser.providers.testing" }

    sourceSets {
        commonMain.dependencies {
            // The helpers' signatures use these types, so each test source set that uses the helpers needs them too.
            api(project(":providers:net"))
            api(libs.ktor.client.mock)
            api(libs.kotlinx.coroutines.test)
        }
    }
}
