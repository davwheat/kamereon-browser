# Release the app

When you publish a GitHub release, the **Release** workflow builds the app and attaches the following files to the release:

| File | Use |
|---|---|
| `kamereon-browser-VERSION.aab` | Upload to Google Play |
| `kamereon-browser-VERSION.apk` | Install directly on an Android device |
| `kamereon-browser-VERSION.ipa` | Upload to App Store Connect |

The version comes from the release tag, and the build number is the workflow's run number. The workflow attaches the files only
if both the Android and the iOS builds succeed.

## Set up signing

Do this once. The workflow reads the following repository secrets:

| Secret | Content |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | The Android upload keystore, in Base64 |
| `ANDROID_KEYSTORE_PASSWORD` | The password of the keystore and its key |
| `APPLE_CERTIFICATE_BASE64` | The Apple Distribution certificate and its private key, as a `.p12` file in Base64 |
| `APPLE_CERTIFICATE_PASSWORD` | The password of the `.p12` file |
| `APPLE_PROFILE_BASE64` | The App Store provisioning profile, in Base64 |

To add a secret, open the repository on GitHub, and then go to **Settings > Secrets and variables > Actions**.

### Android

1. Create an upload key. The alias must be `upload`:

   ```sh
   keytool -genkeypair -storetype PKCS12 -keystore upload.keystore -alias upload \
     -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Copy the keystore in Base64, and save it as `ANDROID_KEYSTORE_BASE64`:

   ```sh
   base64 -i upload.keystore | pbcopy
   ```

3. Save the password as `ANDROID_KEYSTORE_PASSWORD`.
4. Back up the keystore and its password outside the repository.
5. In the Play Console, create the app and use Play App Signing.

Google Play signs the app that it delivers with a different key. A device that has the APK from a GitHub release can't update to
the Google Play version without uninstalling the app first.

### iOS

1. In your Apple developer account, register the bundle ID `dev.davwheat.kamereonbrowser`.
2. In Xcode, go to **Settings > Accounts**, open your team's certificates, and create an **Apple Distribution** certificate.
3. In Keychain Access, export the certificate with its private key as a `.p12` file, and set a password.
4. In your Apple developer account, create an **App Store Connect** distribution profile for the bundle ID and the certificate,
   and then download it.
5. Save both files in Base64, and the password, as the three `APPLE_` secrets:

   ```sh
   base64 -i certificate.p12 | pbcopy
   base64 -i profile.mobileprovision | pbcopy
   ```

6. In App Store Connect, create the app.

The certificate and the profile expire after a year. When you renew them, update the secrets.

## Publish a release

1. On GitHub, draft a release with a tag such as `v1.2.3`. The tag must have three numbers and start with `v`.
2. Publish the release.
3. When the **Release** workflow finishes, download the files from the release.
4. Upload the AAB in the Play Console.
5. Upload the IPA with Apple's Transporter app.

If the workflow fails because of a missing or expired secret, fix the secret and rerun the failed jobs. If you need another
build of a version that a store already has, publish a release with a higher version.
