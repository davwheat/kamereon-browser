# Kamereon Browser

Kamereon Browser is an open-source Android and iOS app for connected cars. It shows a car's battery, charging, climate,
mileage, and location, sends remote commands, and lets you inspect every API call that it makes.

This is an unofficial project. It isn't affiliated with, endorsed by, or supported by Nissan, Renault, Dacia, Alpine,
Hyundai, or any other car maker. Product names and trademarks belong to their owners.

## Supported accounts

The app supports European accounts only.

| Maker | Service | Status |
|---|---|---|
| Nissan | NissanConnect Services | Sign-in, car data, climate commands, and location refresh work against the production service. Other commands are unverified. |
| Renault, Dacia, Alpine | MyRenault, MyDacia, MyAlpine | Implemented from other open-source clients. Unverified with a real account. |
| Hyundai | Bluelink | Implemented from other open-source clients. Unverified with a real account. |

The features that you see depend on the car and on its active services. To explore the app without an account, use the
built-in demo.

## Before you use it

- The app relies on undocumented APIs. A car maker can change or block them at any time.
- Commands act on a real car. Refresh commands also wake the car and use its 12 V battery.
- Using an unofficial client might breach your car maker's terms of service.

## Privacy

The app talks directly to the car makers' servers. It has no server of its own. It stores session tokens encrypted on the
device, and it never stores your password or PIN.

## Build the app

To build a debug APK, run the following command:

```sh
./gradlew :app:assembleDebug
```

For the prerequisites, the iOS build, and the tests, see [Build and run the app](./docs/building.md).

## Documentation

For the architecture, the design rules, and the API references, see the [documentation index](./docs/README.md). To
contribute, see [Contributing](./CONTRIBUTING.md).

## Licence

Kamereon Browser is licensed under the [GNU General Public License v3.0](./LICENSE), with an additional permission to
distribute it through app stores. See [App store exception](./LICENSE-EXCEPTION.md).

The app includes values, fonts, and icons from other projects under their own licences. The notices are in
[`app/ui/src/commonMain/composeResources/files/licenses/`](./app/ui/src/commonMain/composeResources/files/licenses/).
