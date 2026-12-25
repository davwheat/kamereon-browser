# Documentation

## App

| Page | Content |
|---|---|
| [Build and run the app](./building.md) | Prerequisites, builds, and tests on Android and iOS |
| [Release the app](./releasing.md) | Signing secrets and publishing a release |
| [Architecture](./architecture.md) | Modules, sessions, commands, and adding a brand |
| [Privacy policy](./privacy.md) | What the app sends and stores, and how to delete it |
| [Account deletion](./account-deletion.md) | Removing local app data and deleting manufacturer accounts |
| [Design system](./design-system.md) | Colour, type, shape, motion, haptics, and copy rules |

## APIs

All APIs here are undocumented European services.

| Page | Content |
|---|---|
| [Nissan sign-in](./nissan-auth.md) | OneID, Kamereon token exchange, and request headers |
| [Nissan endpoints](./nissan-endpoints.md) | Requests, response fields, and commands |
| [Nissan vehicles](./nissan-vehicles.md) | Model codes, platform generations, and service IDs |
| [Renault, Dacia, and Alpine](./renault.md) | Gigya sign-in and the Renault group gateway |
| [Hyundai](./hyundai.md) | Bluelink Europe |

### Verified and unverified

- **Verified:** observed against production for at least one car (other models may still differ).
- **Unverified:** not yet tested against a live car — sourced from other open-source clients or inferred from names and values.

Each API page states its default and marks exceptions.

## Terms

| Term | Meaning |
|---|---|
| Kamereon | Connected-car backend used by the Renault–Nissan–Mitsubishi Alliance |
| OneID | Nissan's customer identity service (WSO2 Identity Server) |
| Gigya | SAP customer identity service used by Renault, Dacia, and Alpine |
| `bff-web`, `car-adapter`, `user-adapter` | Kamereon services called by Nissan's app |
| `kca`, `kcm` | Adapters behind the Renault gateway (`kca` is the car adapter; `kcm` handles newer vehicle features) |
| CCI | Hyundai's token service |
| CCS2 | Hyundai's newer connected-car protocol; Nissan also uses this name for `ccsGen` `1` cars |
| HKC | [hyundai_kia_connect_api](https://github.com/Hyundai-Kia-Connect/hyundai_kia_connect_api), an open-source Python client |
