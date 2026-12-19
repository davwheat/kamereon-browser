# Implementation notes

Lessons from building and debugging clients against these APIs. Each item cost time to find.

## Nissan sign-in

- **Custom-scheme redirect.** Without `response_mode=form_post`, OneID answers `302` with `Location: com://wso2.service.nci?code=…`.
  OkHttp doesn't follow a redirect to an unknown scheme, so the code can be read from the `Location` header if automatic
  redirects are turned off for that call. `URLSession` on Apple platforms fails that request with `NSURLErrorDomain -1002`
  when it follows redirects itself. In Ktor, set `followRedirects = false` on the sign-in client and follow each redirect by
  hand: that works with both the OkHttp and the Darwin engines. With `response_mode=form_post`, the code arrives in a page
  and no redirect handling is needed. Support both.
- **Cookies.** The `authorize` and `commonauth` calls share a session cookie. Use one cookie jar for the sign-in, and clear it, or send
  `prompt=login`, before signing in to a second account.
- **HTML parsing.** The code page has `name="code"value="…"` with no space between the attributes, and the sign-in page quotes
  `sessionDataKey` with single quotes. A pattern that expects whitespace before an attribute, or only double quotes, fails. Use an
  HTML parser.
- **Wrong password.** OneID returns the sign-in form again with `200`. Detect the form; there's no error status.
- **Alternative.** The official app uses a web view and intercepts the redirect. On Android, a Custom Tab with an intent filter for
  `com://wso2.service.nci` does the same without handling the password. The official app declares that scheme too, so Android might
  ask which app opens it.
- **Token storage.** Keep the Kamereon refresh token in encrypted storage: the Android Keystore on Android, and the Keychain on
  iOS. On a failed refresh, sign in again.
- **Concurrent refreshes.** Several screens load at once. Share one in-flight sign-in or refresh between them.

## Nissan requests

- **`Accept: */*`.** bff-web answers `406` to `application/json` on `charges` and to `application/vnd.api+json` on `battery-status`.
  OkHttp sends no `Accept` header by default, which also works.
- **URL-encode `canGen`.** `C1A_HS EVO` contains a space.
- **Join URLs with care.** One client built `…/bff-webv3/cars/…` by leaving out a slash, and the battery page of every
  car on that path was blank.
- **`401`:** refresh the token once and replay. **`403` and `404` on an optional endpoint:** the car doesn't have the feature, or
  has no data yet. Don't sign in again on `403`, which adds a full sign-in to every refused call.
- **`404` on `charges` and `location`** means "no data", not "no route".

## Nissan responses

- **Every field is optional.** The Micra omits `plugStatus` and `chargingRemainingTime` when unplugged, and returns them when
  plugged in. Model every attribute as nullable, and give the parser defaults.
- **Dates.** `lastUpdateTime` comes with milliseconds, with seconds, or with minutes only. Parse with an ISO 8601 parser
  that makes the seconds optional, not with fixed patterns. `java.time.Instant.parse` handles only the first two forms.
- **Numbers.** `chargingStatus` is a float (`0.3`). `batteryLevel` is an integer on the cars seen, but read it as a number.
- **`chargeStatus` and `chargingStatus`.** The older car-adapter `v1` battery response uses `chargeStatus`; `v3` uses `chargingStatus`.
- **Don't swallow errors.** A battery page that uses `try`/`finally` with no `catch` shows an empty page
  and no message when a parse fails. Show which call failed and with which status: on these APIs, that's the main diagnostic.

## Choosing features per car

- Route on `canGeneration` and on endpoint answers, not on `modelName`. See [Nissan vehicles](./nissan-vehicles.md#recommended-routing).
- Service IDs differ between generations. The Micra and the ZE1 Leaf use the classic numbers (`299`, `319`, `366`), and the ZE2
  Leaf uses the 800 and 900 range. A check for `299` and `303` hides charge control on a ZE2 Leaf, perhaps wrongly.
- Remember a `403` per VIN and endpoint, and offer a manual retry.

## Commands

- A command answers at once with an action ID. The car acts later, or not at all.
- **An accepted command isn't a successful command.** Confirm with the action status, or by reading the state again after a delay.
  On Renault, a climate `cancel` was accepted by a car that needed `stop`, and nothing happened.
- A refresh command wakes the car and uses its 12 V battery and data allowance. Don't send one on every screen load.
- Location on the Micra arrived long after the refresh command: not within two minutes, but by the next day.

## Signed-in accounts

The owner can be signed in to several makers at once, with one account per `Brand`. Every account's cars appear in one car
list, and each call for a car goes to the account that listed it.

- **Storage.** The token store holds every account's `StoredSession` as one value: `{"sessions":[…]}`. The single-account
  versions stored one flat object with a `brand` field, and that shape still loads as one account. A session that the app
  can't read, such as one for a brand that it doesn't know, is left out, and the others still load.
- **Writes.** Every write replaces the whole set under one lock, and names the account that it writes for. A backend's save
  that began before its account's sign-out can't bring the account back. Two accounts that save at once can't lose each
  other's rotated tokens, which matters for Hyundai: its refresh tokens work only once.
- **Restore.** Each account restores on its own, at the same time as the others. An account whose credentials no longer
  work is removed. An account whose restore fails for another reason, such as no network, stays stored for the next launch.
- **Removal.** Signing out of an account, or its expiry, removes only that account: its stored session, its cars, their
  settings, its running commands, and a PIN prompt that one of its commands waits for. The call log clears when the last
  account goes. When an account expires while others remain, the app shows a notice and offers to sign in again.
- **Replacement.** Signing in to a maker that's already signed in replaces that account. The old account stays until the new
  sign-in succeeds.
- **The demo** is never beside a real account. The sign-in screen offers it only when no account is signed in, and signing in
  to a maker ends it.
- **Car list failures.** When one account's car list doesn't load, the other accounts' cars still show. The Car screen names
  the account in a snackbar, and the account's row in the cars sheet shows it.

## Charging power

No Nissan endpoint gives the power in kW. An estimate:

```
power_kW = capacity_kWh × (limit_% − level_%) / 100 / (remaining_minutes / 60)
```

The estimate needs the charge limit. The Micra doesn't report one (`minimum-charge-limit` answers `403`), so with 100% assumed, a
car that stops at 80% shows about 12 kW on a 7.4 kW charger. Ask the owner for the limit when the car doesn't report it.

## Renault

- Gigya reports failures in the JSON `statusCode`, with HTTP `200`.
- `connectedStatus` and `vehicleDetails` can be missing from the vehicle list.
- The `kcm` paths use `vehicles/{vin}`, and the `kca` paths use `cars/{vin}`.
- The gateway accepts a command that the car ignores, such as the wrong climate stop action. Confirm a command by reading the
  car's state again, not by the accepted answer.
- One Gigya sign-in can hold several accounts, one per brand. Choose the account by its type and status, not by its position.
- `chargingInstantaneousPower` has no reliable unit across models. See [Car data](./renault.md#car-data).

## Hyundai

- Every value that Hyundai can rotate is in `HyundaiConstants.kt`. When sign-in fails with `9035`, `9036`, or `9037`,
  update that file from HKC and evcc. See [Rotation risk](./hyundai.md#rotation-risk).
- A CCI refresh can rotate the refresh token. Store the new tokens before you use them, or a crash between the two loses
  the session.
- The vehicle API answers a failure with HTTP `200` and `retCode` `F`. Read `resCode`, not the HTTP status.
- Hyundai locks the PIN after five wrong attempts. Stop before the last one, and never store the PIN.
- Status times have no time zone. The app reads them as Central European time, as HKC does for Europe.

## Open questions

- The fields of `CAR/v2/cars/{vin}/battery-status` and `CAR/v1/cars/{vin}/charge-mode`, which both answer `200` on the Micra.
- Whether the ZE2 Leaf answers on `CAR/v1/cars/{vin}/battery-status`, and whether it has trip history.
- The meaning of the ZE2 Leaf's service IDs.
- Charge start and stop on any Nissan: never sent to a car for these notes.
- The action status values on failure, and whether the polling host accepts a third-party token.
- Units of `batteryCapacity` and `batteryAvailableEnergy`.
- The Nissan `realm` and `idp` values, and whether `customerid` equals `userId`.
- Which cars use `ev/settings`, and the values of `chargeModeRq` and `programType`.
- Nissan sign-in with two-factor authentication: not seen.
