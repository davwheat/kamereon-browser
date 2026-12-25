# Architecture

Kamereon Browser is a Kotlin Multiplatform app sharing UI (Compose Multiplatform), data layer, and API clients across
Android and iOS. Metro handles dependency injection and Ktor handles HTTP.

## Modules

| Module | Content |
|---|---|
| `build-logic/` | Convention plugins configuring Android and iOS targets |
| `:data:api` | Models and repository interfaces |
| `:data:impl` | Repositories, session storage, command follow-up, PIN broker, and preferences (brand-agnostic) |
| `:providers:api` | Contract implemented by each provider module |
| `:providers:net` | Shared HTTP transport, call log, and redactor |
| `:providers:nissan`, `:providers:renault`, `:providers:hyundai` | Brand integrations |
| `:providers:demo` | Demo account returning Nissan wire-format JSON parsed by Nissan's parsers |
| `:providers:testing` | Shared test utilities for provider modules |
| `:app:ui` | Theme, components, formatters, haptics, icons, and fonts |
| `:car`, `:charge`, `:climate`, `:inspector`, `:signin` | Feature modules (`api` exposes entry points; `impl` holds screens and view models) |
| `:shared` | App shell, navigation, DI graphs, and the iOS framework |
| `:app` | Android app module |
| `iosApp/` | Xcode project |

## Platform-specific code

Shared code lives in `src/commonMain`. Platform code lives in `src/androidMain` or `src/iosMain` behind `expect`
declarations or Metro-bound interfaces.

| Area | Android | iOS |
|---|---|---|
| Session storage | DataStore encrypted with Android Keystore | Keychain (after first unlock, this device only) |
| HTTP engine | OkHttp (20 s connect, 45 s read timeout) | Darwin (45 s timeout) |
| Colour | Dynamic colour on Android 12+ | Fallback scheme |
| Opening car location | `geo:` intent | Apple Maps |

## Accounts and sessions

Users can sign in to one account per `Brand`, across multiple brands at once. All cars appear in one list, and each call
routes to the account that returned that car.

- **Storage:** the token store saves all sessions under one JSON value, `{"sessions":[…]}`. It still reads the older
  single-object format with a `brand` field, and skips unreadable sessions.
- **Writes:** every write replaces the full set under a lock and tags its account, so late saves can't resurrect a
  signed-out account and concurrent writes can't drop rotated tokens.
- **Restore:** accounts restore independently. Expired/rejected credentials remove the account; transient failures (like
  being offline) keep it for the next launch.
- **Sign-out:** removes only that account's session, cars, settings, in-flight commands, and pending PIN prompt. The call
  log clears when the last account signs out.
- **Replacement:** signing in to an already-signed-in brand replaces the old account only after the new sign-in succeeds.
- **Demo:** only available when no real account is signed in.

Share one in-flight sign-in or token refresh across concurrent callers — several screens load at once, and some refresh
tokens are single-use.

## Unavailable features

Feature support varies even within the same model. Gate UI on endpoint responses and `VehicleCapabilities`, not on model
names.

Backends distinguish unsupported features, empty data, and failed calls. Cache unsupported results per VIN so they aren't
retried on every refresh, while letting the user re-check manually.

## Commands

Servers accept commands before the car executes them, and accepted commands can still fail. After sending one, the app
checks action status or re-reads vehicle state. If neither confirms in time, the command is marked unconfirmed.

Refresh commands wake the car and use its 12 V battery and mobile data, so send them only when explicitly requested.

## Add a brand

1. Create a module under `providers/`, then add it to `settings.gradle.kts` and `:shared`'s dependencies.
2. Implement `AccountGateway` from `:providers:api`: sign-in, session persistence, and a `VehicleBackend` reporting
   `VehicleCapabilities`.
3. Register the gateway with `@ContributesIntoSet(AppScope::class)`.
4. Contribute `RedactionRules` so the call log hides its tokens and identifiers.
5. Add an entry to `Brand` (its order sets the sign-in screen order).
6. Document the API in `docs/`.

Every brand must have exactly one gateway; a test in `:shared` enforces this at build/test time.
