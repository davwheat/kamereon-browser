# Kamereon Browser

> [!NOTE]
> 
> This was basically exclusively generated with LLMs (Anthropic's Claude and Google's Gemini).

An open-source Android and iOS app for connected cars. View battery, charging, climate, mileage, and location, send remote
commands, and inspect every API call the app makes.

This is an unofficial project and is not affiliated with, endorsed by, or supported by Nissan, Renault, Dacia, Alpine,
Hyundai, or any other manufacturer. Product names and trademarks belong to their owners.

## Supported accounts

European accounts only.

| Brand | Service | Status |
|---|---|---|
| Nissan | NissanConnect Services | Sign-in, car data, climate commands, and location refresh work against production. Other commands are unverified. |
| Renault, Dacia, Alpine | MyRenault, MyDacia, MyAlpine | Built from other open-source clients; unverified with a real account. |
| Hyundai | Bluelink | Built from other open-source clients; unverified with a real account. |

Available features depend on the car and its active services. Use the built-in demo to try the app without an account.

## Caveats

- These APIs are undocumented and can change or break at any time.
- Remote commands act on a real car. Refresh commands wake the car and use its 12 V battery.
- Using an unofficial client may breach your manufacturer's terms of service.

## Privacy

The app connects directly to the manufacturers' servers and has no backend of its own. Session tokens are stored encrypted
on-device; passwords and PINs are never stored. See the [privacy policy](./docs/privacy.md) and [account deletion](./docs/account-deletion.md).

## Build

```sh
./gradlew :app:assembleDebug
```

See [Build and run the app](./docs/building.md) for prerequisites, iOS builds, and tests.

## Documentation

- [Documentation index](./docs/README.md) — architecture, design rules, and API notes
- [Contributing](./CONTRIBUTING.md)

## Licence

Licensed under the [GNU General Public License v3.0](./LICENSE) with an [app store exception](./LICENSE-EXCEPTION.md).

Third-party notices for included values, fonts, and icons live in
[`app/ui/src/commonMain/composeResources/files/licenses/`](./app/ui/src/commonMain/composeResources/files/licenses/).
