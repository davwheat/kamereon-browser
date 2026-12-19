# Kamereon API notes

These pages record what is known about the HTTP APIs behind the Nissan, Renault group, and Hyundai connected-car apps, and
how to build this project's app against them. The Nissan and Renault group apps run on the Kamereon platform, with different
sign-in systems and different hosts. Hyundai's Bluelink is a separate service.

| Page | Content |
|---|---|
| [Nissan sign-in](./nissan-auth.md) | OneID (OAuth 2.0 with PKCE), the Kamereon token, refresh, and headers |
| [Nissan endpoints](./nissan-endpoints.md) | Every known request, with bodies, response fields, and enum values |
| [Nissan vehicles](./nissan-vehicles.md) | Generations, model codes, service IDs, and what three real cars return |
| [Renault, Dacia, and Alpine](./renault.md) | Gigya sign-in, two-factor authentication, and the Kamereon endpoints |
| [Hyundai](./hyundai.md) | Bluelink Europe: the CCI sign-in, the fingerprint and stamp, the vehicle API, commands, and the PIN |
| [Implementation notes](./implementation-notes.md) | Faults seen in other clients, and advice for a native client |
| [Build and run the app](./building.md) | Prerequisites, the module layout, and the commands that build, test, and run the app on Android and iOS |
## How reliable each statement is

Every page marks where a statement comes from:

| Mark | Meaning |
|---|---|
| **Live** | Seen in a response from the production service on December 18 or 19, 2026, with a 2025 Micra EV. |
| **Reported** | Seen in the output of a read-only check script that another owner ran on December 19, 2026, with two Leafs. Only statuses and field names were shared, not full responses. |
| **APK** | Read in the decompiled NissanConnect Services Android app, version 4.4.0 (build 2246, package `eu.nissan.nissanconnect.services`, code in `org.kamereon.service`). Static reading only. |
| **Client** | Taken from the source of another client, such as evcc, renault-api, hyundai_kia_connect_api, or bluelinky. Not checked here against a server. |
| **Inferred** | A conclusion from names or context. Treat it as a guess. |

Nothing about Renault, Dacia, or Alpine was checked with a real account for these notes. That page is **Client** throughout,
apart from one **Live** check that the Gigya host accepts the public API key. Nothing about Hyundai was checked with a
server at all: that page is **Client** throughout.

## Other car makers

- **Hyundai:** see [Hyundai](./hyundai.md), which comes from the hyundai_kia_connect_api and evcc sources. The app
  talks to Bluelink directly, and never through a third-party proxy, so the owner's password and PIN go only to Hyundai.
- **Kia and Genesis:** not covered. They use the same Bluelink platform with their own constants.
- **Another maker:** in the app, each maker is one more module under `providers/`. The module implements
  `AccountGateway` from `:providers:api` (a sign-in, a stored session, and a `VehicleBackend` that reports each car's
  `VehicleCapabilities`), contributes the gateway to the app graph with `@ContributesIntoSet(AppScope::class)`, and
  contributes its `RedactionRules` for the call log. Add the maker to the `Brand` enum with its account name, and add
  the module to `settings.gradle.kts` and to the dependencies of `:shared`. The sign-in screen offers makers in the
  enum's order, and the app refuses to start if a brand has no gateway or more than one. The owner can be signed in to one
  account per brand at a time, and to several brands at once.
- **Nissan outside Europe:** not covered. North America uses a separate API.
- **Older Nissan Leaf (Carwings, before 2019):** not covered. It used a different service.

## Terms

| Term | Meaning |
|---|---|
| Kamereon | The Renault–Nissan alliance back end for connected cars. |
| OneID | Nissan's customer identity service (`login.mynissan-account.com`), built on WSO2 Identity Server. |
| Gigya | The customer identity service (SAP) that Renault, Dacia, and Alpine use. |
| `bff-web`, `car-adapter`, `user-adapter` | The three Nissan-facing Kamereon services. See [Nissan endpoints](./nissan-endpoints.md). |
| `kca`, `kcm` | Two adapters behind the Renault gateway: `kca` is the car adapter, `kcm` holds newer vehicle functions. |
| `canGeneration` | The vehicle's CAN architecture generation, for example `GEN3` or `C1A_HS EVO`. It decides which battery endpoint answers. |
| CCI | Hyundai's token service for its OneApp (`cci-api-eu.hyundai.com`). |
| CCS2 | The newer Hyundai connected-car protocol. A car reports it with `ccuCCS2ProtocolSupport` `1`. |
| XFK | The APK's name for a cross-badged vehicle with `ccsGen` `1`, that is, a Renault-built Nissan such as the 2025 Micra. |
