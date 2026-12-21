# Contributing

Bug reports, API findings, and pull requests are welcome.

## Protect personal data

API responses contain personal data. Before you share a response, a log, or a screenshot, remove the following:

- VINs, registration numbers, and account, user, and vehicle IDs
- Names, email addresses, and postal addresses
- Tokens, cookies, passwords, and PINs
- Coordinates, and dates that show when somebody used a car

The app's call inspector hides known sensitive values, but check its output before you share it. In tests, use invented
values and `example.com` addresses.

## Report an API finding

State the following:

- The maker, the model code, and the platform generation (`canGeneration` on Nissan)
- The request path, the HTTP status, and the names of the fields in the response
- Whether you saw the result from the production service or read it in another project's source

Test commands only on a car that you own or have permission to use.

## Submit a change

1. Set up the project as described in [Build and run the app](./docs/building.md).
2. If you change a screen, follow the [design system](./docs/design-system.md).
3. Add or update tests for the behaviour that you change.
4. Run the tests:

   ```sh
   ./gradlew allTests
   ```

5. If you change how the app uses an API, update that API's page in `docs/`.

By submitting a change, you agree to license it under the [GPL-3.0](./LICENSE) with the
[app store exception](./LICENSE-EXCEPTION.md).

If you copy code or data from another project, check that its licence is compatible with GPL-3.0, and add its notice to
`app/ui/src/commonMain/composeResources/files/licenses/`.

To add support for another car maker, see [Add a car maker](./docs/architecture.md#add-a-car-maker).
