# Build and run the app

This page explains how to build, run, and test the app on Android and iOS. For the module layout, see
[Architecture](./architecture.md).

## Prerequisites

- The Android SDK with API level 37. The app runs on Android 8 (API level 26) and higher.
- A JDK to start Gradle. Gradle downloads the JDK that its daemon needs.
- For iOS, a Mac with Xcode. The app runs on iOS 16 and higher.

## Android

To build a debug APK, run the following command from the repository root:

```sh
./gradlew :app:assembleDebug
```

To run the app on a device or an emulator, open the project in Android Studio and run the `:app` module.

## iOS

To run the app, open `iosApp/iosApp.xcodeproj` in Xcode and run the `iosApp` scheme.

To build for the simulator from the command line, run the following command from the repository root:

```sh
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -destination 'generic/platform=iOS Simulator' ARCHS=arm64 build
```

Each Xcode build runs `./gradlew :shared:embedAndSignAppleFrameworkForXcode`, which compiles the shared Kotlin code into the
`Shared` framework. The project supports only Apple silicon simulators.

### Run on a physical device

The simulator doesn't need a signing team. To run the app on a device, create the `iosApp/Configuration/Local.xcconfig` file
with the following content:

```
DEVELOPMENT_TEAM = TEAM_ID
```

Replace `TEAM_ID` with your Apple developer team ID. Git ignores this file. If your team can't register the app's bundle ID,
also set `PRODUCT_BUNDLE_IDENTIFIER` in the file.

## Tests

To run the Kotlin tests on the Android host and on the iOS simulator, run the following command:

```sh
./gradlew allTests
```

To run the iOS UI smoke test, which opens the demo and visits every destination, run the following command:

```sh
xcodebuild test -project iosApp/iosApp.xcodeproj -scheme iosAppUITests \
  -destination 'platform=iOS Simulator,name=SIMULATOR_NAME'
```

Replace `SIMULATOR_NAME` with the name of an installed simulator. To list the simulators, run `xcrun simctl list devices`.

If a command reports that it requires Xcode, then `xcode-select` points at the command-line tools. Put
`DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer` before the command.
