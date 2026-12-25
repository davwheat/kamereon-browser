# Release the app

Publishing a GitHub release triggers the **Release** workflow, which builds and attaches:

| File | Use |
|---|---|
| `kamereon-browser-VERSION.aab` | Google Play upload |
| `kamereon-browser-VERSION.apk` | Direct Android install |
| `kamereon-browser-VERSION.ipa` | App Store Connect upload |

The version comes from the release tag; the build number is the workflow run number. Files are only attached if both
Android and iOS builds succeed.

## Signing setup (one-time)

Add these secrets under **Settings > Secrets and variables > Actions**:

| Secret | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded Android upload keystore |
| `ANDROID_KEYSTORE_PASSWORD` | Password for the keystore and key |
| `APPLE_CERTIFICATE_BASE64` | Base64-encoded Apple Distribution `.p12` (certificate + private key) |
| `APPLE_CERTIFICATE_PASSWORD` | Password for the `.p12` file |
| `APPLE_PROFILE_BASE64` | Base64-encoded App Store provisioning profile |

### Android

1. Create an upload key with alias `upload`:

   ```sh
   keytool -genkeypair -storetype PKCS12 -keystore upload.keystore -alias upload \
     -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Base64-encode the keystore and save it as `ANDROID_KEYSTORE_BASE64`:

   ```sh
   base64 -i upload.keystore | pbcopy
   ```

3. Save the password as `ANDROID_KEYSTORE_PASSWORD`.
4. Back up the keystore and password outside the repo.
5. Create the app in Play Console with Play App Signing enabled.

Google Play re-signs APKs with a different key, so a sideloaded GitHub release APK can't be updated in place from Play
Store without uninstalling first.

### iOS

1. Register bundle ID `dev.davwheat.kamereonbrowser` in your Apple developer account.
2. Create an **Apple Distribution** certificate in Xcode (**Settings > Accounts**).
3. Export the certificate and private key from Keychain Access as a password-protected `.p12`.
4. Create and download an **App Store Connect** provisioning profile for that bundle ID and certificate.
5. Base64-encode both files and store them with the password as the three `APPLE_` secrets:

   ```sh
   base64 -i certificate.p12 | pbcopy
   base64 -i profile.mobileprovision | pbcopy
   ```

6. Create the app in App Store Connect.

Certificates and profiles expire after a year — update the secrets when you renew them.

## Publishing a release

1. Draft a GitHub release tagged `v1.2.3` (must be three numbers prefixed with `v`).
2. Publish the release.
3. Download the attached artifacts once the **Release** workflow finishes.
4. Upload the AAB to Play Console.
5. Upload the IPA via Apple's Transporter app.

If a secret is missing or expired, update it and rerun the failed jobs. To ship a new build of a version already in a
store, bump the tag.
