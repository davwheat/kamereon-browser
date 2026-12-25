# Build and run the app

See [Architecture](./architecture.md) for the module layout.

## Prerequisites

- Android SDK with API level 37 (app supports Android 8 / API 26+)
- A JDK to launch Gradle (Gradle downloads its own daemon JDK)
- A Mac with Xcode for iOS (app supports iOS 16+)

## Android

Build a debug APK from the repo root:

```sh
./gradlew :app:assembleDebug
```

To run on a device or emulator, open the project in Android Studio and run `:app`.

## iOS

Open `iosApp/iosApp.xcodeproj` in Xcode and run the `iosApp` scheme.

From the command line (simulator):

```sh
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -destination 'generic/platform=iOS Simulator' ARCHS=arm64 build
```

Xcode builds invoke `./gradlew :shared:embedAndSignAppleFrameworkForXcode` to compile the shared Kotlin code into the
`Shared` framework. Only Apple silicon simulators are supported.

### Physical device

Simulators don't need signing. To run on a device, create an untracked `iosApp/Configuration/Local.xcconfig`:

```
DEVELOPMENT_TEAM = TEAM_ID
```

If your team can't register the bundle ID, also set `PRODUCT_BUNDLE_IDENTIFIER` there.

## Tests

Run Kotlin tests on both the Android host and the iOS simulator:

```sh
./gradlew allTests
```

Run the iOS UI smoke test (opens the demo and visits every tab):

```sh
xcodebuild test -project iosApp/iosApp.xcodeproj -scheme iosAppUITests \
  -destination 'platform=iOS Simulator,name=SIMULATOR_NAME'
```

List available simulators with `xcrun simctl list devices`.

If a command says it requires Xcode, prefix it with `DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer`.
