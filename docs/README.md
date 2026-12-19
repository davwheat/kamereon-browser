# Kamereon API notes

These pages record what is known about the HTTP APIs behind the Nissan and Renault group connected-car apps.
Both run on the Kamereon platform, with different sign-in systems and different hosts.

| Page | Content |
|---|---|
| [Nissan sign-in](./nissan-auth.md) | OneID (OAuth 2.0 with PKCE), the Kamereon token, refresh, and headers |
| [Nissan endpoints](./nissan-endpoints.md) | Every known request, with bodies, response fields, and enum values |
| [Nissan vehicles](./nissan-vehicles.md) | Generations, model codes, service IDs, and what three real cars return |
| [Renault, Dacia, and Alpine](./renault.md) | Gigya sign-in, two-factor authentication, and the Kamereon endpoints |
| [Implementation notes](./implementation-notes.md) | Faults seen in other clients, and advice for a native Android client |

## How reliable each statement is

Every page marks where a statement comes from:

| Mark | Meaning |
|---|---|
| **Live** | Seen in a response from the production service on December 18 or 19, 2026, with a 2025 Micra EV. |
| **Reported** | Seen in the output of a read-only check script that another owner ran on December 19, 2026, with two Leafs. Only statuses and field names were shared, not full responses. |
| **APK** | Read in the decompiled NissanConnect Services Android app, version 4.4.0 (build 2246, package `eu.nissan.nissanconnect.services`, code in `org.kamereon.service`). Static reading only. |
| **Client** | Taken from the source of another client, such as evcc or renault-api. Not checked here against a server. |
| **Inferred** | A conclusion from names or context. Treat it as a guess. |

Nothing about Renault, Dacia, or Alpine was checked live for these notes. That page is **Client** throughout.

## Other car makers

- **Hyundai:** no direct API knowledge. The one client studied reaches Bluelink through a private proxy.
  The response of its status call mirrors the Bluelink `vehicleStatus` structure (`evStatus.batteryStatus`, `evStatus.batteryPlugin`,
  `evStatus.remainTime2`, `evStatus.drvDistance`, `vehicleLocation.coord`, `odometer`). For a direct client, start from an
  open-source Bluelink library instead.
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
| XFK | The APK's name for a cross-badged vehicle with `ccsGen` `1`, that is, a Renault-built Nissan such as the 2025 Micra. |
