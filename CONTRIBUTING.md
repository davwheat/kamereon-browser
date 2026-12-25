# Contributing

Bug reports, API findings, and pull requests are welcome.

## Protecting personal data

API responses contain personal data. Before sharing a response, log, or screenshot, strip out:

- VINs, registration numbers, and account, user, or vehicle IDs
- Names, email addresses, and postal addresses
- Tokens, cookies, passwords, and PINs
- Coordinates and timestamps that show when someone used a car

The in-app call inspector redacts known sensitive fields, but review its output before posting. Use invented values and
`example.com` addresses in tests.

## Reporting API findings

Include:

- Brand, model code, and platform generation (`canGeneration` on Nissan)
- Request path, HTTP status, and response field names
- Whether the result came from production or another project's source

Only test commands on a car you own or have permission to use.

## Submitting a change

1. Follow [Build and run the app](./docs/building.md) to set up the project.
2. Follow the [design system](./docs/design-system.md) for UI changes.
3. Add or update tests for changed behaviour.
4. Run `./gradlew allTests`.
5. Update the matching page in `docs/` if you change how an API is called.

By contributing, you agree to license your work under [GPL-3.0](./LICENSE) with the
[app store exception](./LICENSE-EXCEPTION.md).

If you bring in code or data from another project, check that its licence is compatible with GPL-3.0 and add its notice to
`app/ui/src/commonMain/composeResources/files/licenses/`.

To support another brand, see [Add a brand](./docs/architecture.md#add-a-brand).
