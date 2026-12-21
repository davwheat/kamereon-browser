# Architecture

The app is a Kotlin Multiplatform project. Android and iOS share the screens (Compose Multiplatform), the data layer, and
the API clients. Metro provides dependency injection, and Ktor provides HTTP.

## Modules

| Module | Content |
|---|---|
| `build-logic/` | The convention plugins that set up the Android and iOS targets of each module |
| `:data:api` | The models and the repository interfaces |
| `:data:impl` | Repositories, session storage, command follow-up, the PIN broker, and preferences. Contains no code for a specific maker. |
| `:providers:api` | The contract that each maker's module implements |
| `:providers:net` | The HTTP transport, the call log, and the redactor that the makers' modules share |
| `:providers:nissan`, `:providers:renault`, `:providers:hyundai` | One car group each |
| `:providers:demo` | The demo account, which answers in Nissan's wire format and uses Nissan's parsers |
| `:providers:testing` | Test support for the provider modules |
| `:app:ui` | The theme, components, formatters, haptics, icons, and fonts |
| `:car`, `:charge`, `:climate`, `:inspector`, `:signin` | One feature each. `api` declares the entry point, and `impl` holds the screens and view models. |
| `:shared` | The app shell, navigation, the dependency graphs, and the iOS framework |
| `:app` | The Android application |
| `iosApp/` | The Xcode project |

## Platform-specific code

Shared code goes in `src/commonMain`. Code that needs a platform API goes in `src/androidMain` or `src/iosMain`, behind an
`expect` declaration or an interface that Metro binds for each platform.

| Behaviour | Android | iOS |
|---|---|---|
| Session storage | DataStore, encrypted with an Android Keystore key | The Keychain, readable after the first unlock, on this device only |
| HTTP engine | OkHttp: 20-second connect timeout, 45-second read timeout | Darwin: a single 45-second timeout |
| Colour | Dynamic colour on Android 12 and higher | The fallback scheme |
| Opening the car's position | A `geo:` intent | Apple Maps |

## Accounts and sessions

The owner can be signed in to one account per `Brand`, and to several brands at once. All cars appear in one list, and each
call goes to the account that listed the car.

- **Storage:** the token store holds every session as one value, `{"sessions":[…]}`. It also reads the earlier format, a
  single object with a `brand` field. The app skips a session that it can't read.
- **Writes:** each write replaces the whole set under one lock and names its account. This prevents a late save from
  restoring a signed-out account, and prevents two accounts from losing each other's rotated tokens.
- **Restore:** accounts restore independently. The app removes an account whose credentials no longer work, and keeps one
  whose restore fails for another reason, such as a missing network connection.
- **Sign-out:** only that account's session, cars, settings, running commands, and pending PIN prompt are removed. The call
  log clears when the last account is removed.
- **Replacement:** signing in to the same maker again replaces the account only after the new sign-in succeeds.
- **Demo:** the demo is available only when no account is signed in.

Share one in-flight sign-in or token refresh between concurrent calls. Several screens load at once, and some refresh
tokens work only once.

## Unavailable features

Cars differ in what they support, even within one model. Decide which features to show from the endpoint answers and the
car's `VehicleCapabilities`, not from its model name.

A backend reports a missing feature, missing data, and a failed call as different results. Remember a missing feature for
each VIN so that the app doesn't repeat the call on every refresh, and let the owner check again.

## Commands

A server accepts a command before the car acts on it, and an accepted command can still fail. After sending a command, the
app confirms it from the maker's action status or by reading the car's state again. If neither confirms it in time, the app
shows the command as unconfirmed.

A refresh command wakes the car and uses its 12 V battery and data allowance. Send one only when the owner asks for it.

## Add a car maker

1. Create a module under `providers/`, and add it to `settings.gradle.kts` and to the dependencies of `:shared`.
2. Implement `AccountGateway` from `:providers:api`: the sign-in, the stored session, and a `VehicleBackend` that reports
   each car's `VehicleCapabilities`.
3. Contribute the gateway to the app graph with `@ContributesIntoSet(AppScope::class)`.
4. Contribute the maker's `RedactionRules`, so that the call log hides its tokens and identifiers.
5. Add the maker to the `Brand` enum. The sign-in screen uses the enum's order.
6. Document the API in `docs/`.

Each brand needs exactly one gateway. The app refuses to start otherwise, and a test in `:shared` checks this.
