# Documentation

## The app

| Page | Content |
|---|---|
| [Build and run the app](./building.md) | Prerequisites, builds, and tests on Android and iOS |
| [Release the app](./releasing.md) | Signing secrets, and how to publish a release |
| [Architecture](./architecture.md) | Modules, accounts and sessions, commands, and how to add a car maker |
| [Privacy policy](./privacy.md) | What the app sends and stores, and how to delete it |
| [Design system](./design-system.md) | The rules for colour, type, shape, motion, haptics, and writing |

## The APIs

The makers don't document these APIs. The pages describe the European services only.

| Page | Content |
|---|---|
| [Nissan sign-in](./nissan-auth.md) | OneID, the Kamereon token, and request headers |
| [Nissan endpoints](./nissan-endpoints.md) | Requests, response fields, and commands |
| [Nissan vehicles](./nissan-vehicles.md) | Model codes, platform generations, and service IDs |
| [Renault, Dacia, and Alpine](./renault.md) | Gigya sign-in and the Renault group gateway |
| [Hyundai](./hyundai.md) | Bluelink Europe |

### Verified and unverified statements

- **Verified** means that the production service returned the described result for at least one car. Another car might
  behave differently.
- **Unverified** means that the statement comes from static analysis of an official Android app or from the source of
  another open-source client, or that it's inferred from a name or a value.

Each page states which of the two applies by default and marks the exceptions.

## Terms

| Term | Meaning |
|---|---|
| Kamereon | The connected-car back end of the Renault–Nissan–Mitsubishi Alliance |
| OneID | Nissan's customer identity service, built on WSO2 Identity Server |
| Gigya | The customer identity service (SAP) that Renault, Dacia, and Alpine use |
| `bff-web`, `car-adapter`, `user-adapter` | The Kamereon services that Nissan's app calls |
| `kca`, `kcm` | Two adapters behind the Renault gateway: `kca` is the car adapter, and `kcm` holds later vehicle functions |
| CCI | Hyundai's token service |
| CCS2 | Hyundai's later connected-car protocol. Nissan's app uses the same name for cars with `ccsGen` `1`. |
| HKC | [hyundai_kia_connect_api](https://github.com/Hyundai-Kia-Connect/hyundai_kia_connect_api), an open-source Python client |
