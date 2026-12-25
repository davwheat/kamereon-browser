# Privacy policy

Last updated: December 22, 2026

Kamereon Browser is an unofficial app for viewing and controlling connected cars.

**The developer does not collect any of your data.** There is no app backend, no ads, no analytics, and no tracking.

## What the app sends

Data goes directly to your car manufacturer over an encrypted connection:

- Your email and password when you sign in.
- Your PIN, if your manufacturer asks for one.
- Requests for vehicle data (such as battery level and location) and any commands you send.

Your manufacturer's privacy policy governs how they handle this data.

If you open your car's location in a maps app, that app receives the coordinates. Demo mode uses made-up cars and makes no
network requests to any manufacturer.

## What the app stores locally

- Encrypted sign-in tokens to keep you signed in. Passwords and PINs are never stored.
- Preferences such as distance unit and custom car names. Per-car settings are keyed by vehicle identification number (VIN).
- Recent requests to your manufacturer in the call inspector, kept in memory only and cleared when the app closes. Known
  tokens and personal identifiers are redacted.

If device backups are enabled, Apple or Google may include the app's stored data in your backup.

## Deleting your data

Sign out of an account in the app to remove its local data. On iOS, sign out before uninstalling — the Keychain can retain
sign-in tokens after an app is deleted.

To delete your account or data held by your car manufacturer, see [Account deletion](./account-deletion.md).

## Changes and contact

Updates to this policy are posted here. Questions can be raised on
[GitHub Issues](https://github.com/davwheat/kamereon-browser/issues) — do not include personal data, as issues are public.
