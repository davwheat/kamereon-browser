# Build and run the app on Android and iOS

The app is a Kotlin Multiplatform project. The screens, the data layer, and the API clients are shared Kotlin code, drawn
with Compose Multiplatform on both platforms. This page explains how to build, test, and run the Android app and the iOS
app.

## Prerequisites

- The Android SDK with API level 37. The Android app runs on Android 8 (API level 26) and higher.
- A JDK to start Gradle. Gradle downloads the JDK 25 that its daemon needs (`gradle/gradle-daemon-jvm.properties`).
- For iOS: a Mac with Xcode. The iOS app runs on iOS 16 and higher.

## Module layout

| Module | Content |
|---|---|
| `build-logic/` | The convention plugins `kamereon.kmp.library` and `kamereon.kmp.compose`, which set up the Android and iOS targets for each module |
| `:data:api` | The models and the repository interfaces |
| `:data:impl` | The repositories, session handling and storage, the command follow-up, the PIN broker, and the preferences. It knows no car maker. |
| `:providers:api` | The contract that each car maker's module implements: `AccountGateway`, `VehicleBackend`, `StoredSession`, `PinPrompter`, `DemoBackendFactory`, `RedactionRules`, and the typed API exceptions |
| `:providers:net` | What the makers' modules share: the Ktor transport and its engines, the URL, JSON, and error-body helpers, the call log and its redactor, and the platform's locale and random bytes |
| `:providers:nissan`, `:providers:renault`, `:providers:hyundai` | One car group each. Each module contributes its `AccountGateway`, its hosts, and its `RedactionRules` to the app graph. |
| `:providers:demo` | The demo account, which answers in Nissan's wire format and reads its answers with Nissan's parsers |
| `:providers:testing` | Test support for the provider modules' tests: a `MockEngine` server, a clock, and an `HttpTransport` over them |
| `:app:ui` | The design system: theme, components, formatters, haptics, icons, and fonts. See [Design system](./design-system.md). |
| `:car`, `:charge`, `:climate`, `:inspector`, `:signin` | One feature each. The `api` module declares the feature's entry point, and the `impl` module holds its screens and view models. |
| `:shared` | The app shell, navigation, the Metro dependency graphs (`AndroidAppGraph` and `IosAppGraph`), and the iOS framework named `Shared`. It depends on every car maker's module, so the graphs collect each maker's contributions. Its tests build the same graph and check that each brand has exactly one gateway. |
| `:app` | The Android application: `KamereonApp` and `MainActivity` |
| `iosApp/` | The Xcode project: the SwiftUI entry point and the `iosAppUITests` UI test target |

The project uses Metro for dependency injection, Ktor for HTTP, ksoup for HTML parsing, `kotlin.time` and
`kotlinx-datetime` for dates and times, and Compose Multiplatform resources for strings, icons, and fonts.

## Build and run on Android

To build a debug APK, run the following command from the repository root:

```sh
./gradlew :app:assembleDebug
```

To run the app on a device or an emulator, open the project in Android Studio and run the `:app` module.

## Build and run on iOS

To run the app in Xcode, open `iosApp/iosApp.xcodeproj` and run the `iosApp` scheme.

To build for the simulator from the command line, run the following command from the repository root:

```sh
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -sdk iphonesimulator \
  -destination 'platform=iOS Simulator,name=iPhone 18 Pro' build
```

The simulator doesn't need a signing team. To run the app on a physical device, set `DEVELOPMENT_TEAM` in
`iosApp/Configuration/Config.xcconfig` to your Apple developer team ID.

### How the iOS app gets the Kotlin framework

The `:shared` module builds a static framework named `Shared`. The `iosApp` target has a **Compile Kotlin Framework** build
phase that runs the following command, so each Xcode build compiles the Kotlin code for the selected device or simulator and
embeds it:

```sh
./gradlew :shared:embedAndSignAppleFrameworkForXcode
```

The Swift code calls into the framework in two places. `iOSApp.swift` calls `startKamereon()` at launch, which creates the
dependency graph and starts restoring the stored sessions. `ContentView.swift` shows `MainViewController()`, the Compose UI, in a
SwiftUI view.

## Run the tests

To run the Kotlin tests of every module on the Android host and on the iOS simulator, run the following command:

```sh
DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer ./gradlew allTests
```

You need the `DEVELOPER_DIR` prefix only when `xcode-select` points at the command-line tools instead of Xcode.

To run the iOS UI smoke test, which opens the demo and visits every destination, run the following command:

```sh
xcodebuild test -project iosApp/iosApp.xcodeproj -scheme iosAppUITests \
  -destination 'platform=iOS Simulator,name=iPhone 18 Pro'
```

## Platform-specific code

Each module keeps its shared code in `src/commonMain` and its tests in `src/commonTest`. Code that needs a platform API
goes in `src/androidMain` or `src/iosMain`, behind an `expect` declaration or an interface that Metro binds for each
platform. Keep that code small, and put everything else in `commonMain`.

On Android, the dependency graph supplies the application `Context`, so Android code can inject it. The iOS graph supplies
nothing platform-specific.

### What differs on iOS

| Behaviour | Android | iOS |
|---|---|---|
| Session storage | DataStore, encrypted with an Android Keystore key | The Keychain, readable after the first unlock on this device only |
| HTTP engine and timeouts | Ktor with the OkHttp engine: 20-second connect timeout, 45-second read timeout | Ktor with the Darwin engine: a single 45-second timeout |
| Colour | Dynamic colour on Android 12 and higher | The fallback scheme, always |
| Reduced motion | The animator duration scale is off | **Reduce Motion** is on |
| Haptics | `VibrationEffect` patterns | UIKit feedback generators. See [Haptics](./design-system.md#haptics). |
| Date and number formatting | `java.time.format` and `String.format` with the device's locale | `NSDateFormatter` and `NSNumberFormatter` with the device's locale |
| Opening the car's position | A `geo:` intent to any map app | Apple Maps |
