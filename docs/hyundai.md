# Hyundai (Bluelink Europe)

Hyundai's European connected-car service, Bluelink, has its own sign-in (the CCI identity service) and its own vehicle API.
It isn't part of Kamereon, so nothing on the Nissan or Renault pages applies to it.

**Everything in this page is marked Client.** It comes from the source of two open-source clients: hyundai_kia_connect_api
(HKC, Python, the library behind the Home Assistant integration) and evcc (Go). Where they disagree, a third client,
bluelinky (TypeScript), is named too. Nothing in this page was checked against Hyundai's servers. No request was made with a
real account, a fake account, or a car, because Hyundai flags unusual sign-in activity on accounts.

## Hosts

| Name | URL | Use |
|---|---|---|
| Identity | `https://idpconnect-eu.hyundai.com` | The sign-in pages and the password key |
| CCI | `https://cci-api-eu.hyundai.com` | Tokens: the code exchange, the exchange for a vehicle API token, and refresh |
| Vehicle API | `https://prd.eu-ccapi.hyundai.com:8080` | Vehicles, status, location, commands, the PIN, and command records |

The vehicle API listens on port `8080`. HKC `KiaUvoApiEU.py` names the hosts `LOGIN_FORM_HOST`, `CCI_API_URL`, and
`BASE_URL`.

## Constants and their sources

Hyundai changes some of these values with releases of its OneApp. The app keeps all of them in one file,
`providers/hyundai/src/commonMain/kotlin/dev/davwheat/kamereonbrowser/providers/hyundai/HyundaiConstants.kt`, with the source of
each value next to it.

| Constant | Value or form | Source |
|---|---|---|
| OneApp client ID | `4f4953b5-02e1-4dbc-8599-87e983ee1be5` | HKC `ONEAPP_CLIENT_ID`, evcc `cci.go` |
| Redirect URI | `https://oneapp.hyundai.com/redirect` | HKC `ONEAPP_REDIRECT_URI` |
| Package ID, sent as `client-id` | `com.hyundai.oneapp.eu` | HKC `CCI_PACKAGE_ID` |
| App identity headers | `HyundaiEU`, `1.4.0`, `android`, `14`, `SM-S918B`, `FCM` | HKC `cci_fingerprint.py` |
| Fingerprint key pieces | Three strings from the Android OneApp 1.4.0 build | HKC `cci_fingerprint.py` `_FINGERPRINT_KEYS["Hyundai"]` |
| CCSP service ID | `6d477c38-3ca4-4cf3-9557-2a1929a94654` | HKC `CCSP_SERVICE_ID`, evcc `bluelink.go` |
| CCSP application ID | `014d2225-8495-4735-812d-2616334fd15d` | HKC `APP_ID`, evcc `bluelink.go` |
| Stamp key (CFB) | A 50-byte Base64 value | HKC `CFB`, evcc `Cfb` |
| User agents | `okhttp/4.12.0` on CCI, `okhttp/3.12.0` on the vehicle API, and a Chrome WebView agent ending in `_CCS_APP_AOS` on the identity pages | HKC |

HKC and evcc are MIT-licensed. The app ships their notices, with bluelinky's, in
`app/ui/src/commonMain/composeResources/files/licenses/`.

## Sign-in

### 1. Authorization page and password key

```
GET https://idpconnect-eu.hyundai.com/auth/api/v2/user/oauth2/authorize?response_type=code&client_id=CLIENT_ID&redirect_uri=REDIRECT_URI&lang=en&state=ccsp&country=de
GET https://idpconnect-eu.hyundai.com/auth/api/v1/accounts/certs
```

Follow the redirects of the first request and keep its cookies for the next steps. A page that contains `abusing`, or a
redirect to `/error?status=400`, means Hyundai's web firewall blocked the request.

The second request returns the RSA public key in `retValue`: `kid`, the modulus `n`, and the exponent `e`, both Base64url.

### 2. Password

```
POST https://idpconnect-eu.hyundai.com/auth/account/signin
Content-Type: application/x-www-form-urlencoded

client_id=CLIENT_ID&encryptedPassword=true&password=ENCRYPTED_PASSWORD&redirect_uri=REDIRECT_URI&scope=&nonce=&state=ccsp&username=EMAIL&connector_session_key=&kid=KID&_csrf=
```

Replace `ENCRYPTED_PASSWORD` with the password encrypted with RSA PKCS #1 v1.5 under the key from step 1, written as
lowercase hexadecimal. Don't follow the redirect. Read its `Location` header:

| `Location` contains | Meaning |
|---|---|
| `code=` | Success. Keep the authorization code. |
| `error` with an invalid-credentials message | Wrong email address or password |
| `/web/v1/user/authorization` | The account has terms to accept in the Bluelink app first |
| `authorize` | The sign-in page came back, which HKC treats as wrong credentials |

Some European accounts accept only the first 20 characters of a longer password (HKC issue #1979), so this app sends
the password unchanged and leaves the owner to try a shorter one.

### 3. CCI tokens

```
POST https://cci-api-eu.hyundai.com/auth/v1/token?code=CODE
```

Every CCI request carries the app identity headers (`client-id`, `client-name`, `client-version`, `client-os-code`,
`client-os-version`, `client-device-id`, `client-device-model`, and `client-notification-provider-type`), `locale`,
`timezone`, `App-Request-Id`, `X-Brand` `Hyundai`, `X-Region` `eu`, and two signing headers:

- `X-Timestamp`: the time in milliseconds since the Unix epoch.
- `X-Fingerprint`: HMAC-SHA256 in lowercase hexadecimal. The key is the app identity (package ID, client name, version, and
  OS code) followed by the three key pieces. The message is the same identity, the OS version, the timestamp, and the
  request body with all ASCII whitespace removed. HKC `cci_fingerprint.py` has the exact order.

The response holds seven tokens: `accessToken`, `refreshToken`, `exchangeableAccessToken`, `exchangeableRefreshToken`,
`nonCcsToken`, `nonCcsRefreshToken`, and `idToken`.

### 4. Vehicle API token

```
POST https://cci-api-eu.hyundai.com/auth/v1/token-exchange?serviceType=CCS
authorization: Bearer ACCESS_TOKEN
Authentication: NON_CCS_TOKEN
exchangeable-token: EXCHANGEABLE_ACCESS_TOKEN
non-ccs-token: NON_CCS_TOKEN
```

The response's `accessToken` is the token for the vehicle API. Its `expiresTime` is a lifetime in seconds in HKC and a Unix
time in evcc.

### Refresh

```
POST https://cci-api-eu.hyundai.com/auth/v2/token-refresh
Content-Type: application/json

{"accessToken": …, "refreshToken": …, …}
```

The body holds all seven CCI tokens, and the fingerprint is computed over it. The answer can rotate any of them, and a
`Set-Cookie` header named `t` can carry a new exchangeable token. Error `4111` means the refresh token has expired and the
owner signs in again.

### Fingerprint gate

When the app identity or the key pieces are out of date, CCI answers with code `9035`, `9036`, or `9037`. HKC and evcc
then retry once on Hyundai's older, unsigned `/domain/api` sign-in.

## Vehicle API

### Headers

| Header | Value |
|---|---|
| `Authorization` | `Bearer` and the vehicle API token |
| `ccsp-service-id` | The CCSP service ID |
| `ccsp-application-id` | The CCSP application ID |
| `ccsp-device-id` | The device ID |
| `Stamp` | Base64 of `APPLICATION_ID:TIME` XORed byte by byte with the stamp key |
| `Ccuccs2protocolsupport` | The car's `ccuCCS2ProtocolSupport` flag, `0` or `1` |
| `User-Agent` | `okhttp/3.12.0` |

evcc and bluelinky write the stamp time in milliseconds; HKC writes it in seconds.

Responses wrap the data: `retCode` (`S` or `F`), `resCode`, `resMsg`, and `msgId` for commands.

### Endpoints

All paths are on the vehicle API host. `ID` is the `vehicleId` from the vehicle list, not the VIN.

| Request | Content |
|---|---|
| `GET /api/v1/spa/vehicles` | Vehicles: `vehicleId`, `vin`, `nickname`, `vehicleName`, `type` (`EV`, `PHEV`, `PE`, `HEV`, or `GN`), `year`, and `ccuCCS2ProtocolSupport` |
| `GET /api/v1/spa/vehicles/ID/ccs2/carstatus/latest` | The cached status of a CCS2 car: battery, range, charging, climate, doors, and position in one tree |
| `GET /api/v2/spa/vehicles/ID/status/latest` | The cached status of an older car, in the `vehicleStatus` shape (evcc uses the `v1` path) |
| `GET /api/v1/spa/vehicles/ID/location/park` | The last parked position |
| `GET /api/v1/spa/vehicles/ID/ccs2/carstatus` | Asks a CCS2 car for fresh status |
| `GET /api/v1/spa/vehicles/ID/status` and `…/location` | Asks an older car for fresh status or position |
| `GET /api/v1/spa/notifications/ID/records` | The outcome of recent commands |

### Commands

| Command | CCS2 cars | Older cars |
|---|---|---|
| Start climate | `POST /api/v2/spa/vehicles/ID/ccs2/control/temperature` with `command` `start` and `hvacTemp` in degrees | `POST /api/v1/spa/vehicles/ID/control/temperature` with `action` `start` and a hexadecimal `tempCode` |
| Stop climate | The same path with `command` `stop` | The same path with `action` `stop` |
| Start or stop charging | `POST /api/v2/spa/vehicles/ID/ccs2/control/charge` with `command` `start` or `stop` | `POST /api/v1/spa/vehicles/ID/control/charge` with `action` and `deviceId` |
| Set charge limits | `POST /api/v1/spa/vehicles/ID/charge/target` with `targetSOClist`, one entry per plug type (`0` DC, `1` AC) | The same |

The climate range is 14 to 31.5 °C in steps of 0.5 °C. Older cars take it as a code: the index into that range, in
hexadecimal, followed by `H` (HKC `ApiImplType1.py`). Charge limits are 50 to 100 percent in steps of 10.

HKC sends a CCS2 car's climate and charge commands with an extra header, `AuthorizationCCSP`, that carries a control token.
bluelinky sends it for every car; the app follows HKC.

### PIN and control token

```
PUT https://prd.eu-ccapi.hyundai.com:8080/api/v1/user/pin?token=
Content-Type: application/json

{"deviceId": DEVICE_ID, "pin": PIN}
```

A right PIN returns `controlToken` and `expiresTime`, a lifetime of about 10 minutes. A wrong PIN returns `isMatched`
`false` and `remainCountOnFailedInfo.remainCount`, or `resCode` `4003`. HKC `GspaApiEU.py` records that Hyundai locks the PIN
after five wrong attempts, with `remainCount` counting down from four. Error `4032` means the control token is no longer valid.

### Command outcomes

A command returns a `msgId`. In the records, the entry whose `recordId` equals that `msgId` has a `result`: `success`,
`fail`, `non-response`, or nothing while the car hasn't answered. Requests for fresh status don't appear in the records.

## Quotas

Hyundai limits the number of requests per account each day. HKC maps `resCode` `5091` ("Exceeds number of requests") to a
rate-limit error and points to the bluelinky wiki for the figures. Requests for fresh status wake the car's modem, so they
count most. evcc limits password sign-ins to one every 15 minutes after a rejected refresh.

## Rotation risk

The fingerprint key pieces and app identity come from one build of the Android OneApp. When Hyundai stops accepting that
build, sign-in and refresh fail with `9035`, `9036`, or `9037`, and the app shows "Hyundai changed its sign-in and the app
needs an update."

To update the constants, do the following:

1. Read the newest `cci_fingerprint.py` and `KiaUvoApiEU.py` in HKC, and `vehicle/bluelink/cci.go` and
   `vehicle/bluelink.go` in evcc.
2. Copy the changed values into `HyundaiConstants.kt`, and update the source comments.
3. If the fingerprint's message or key order changed, update `CciFingerprint` in `HyundaiSigning.kt` and the vectors in
   `HyundaiSigningTest.kt`.
4. Run the `:providers:hyundai` tests on Android and iOS.

## What this app implements

The `:providers:hyundai` module implements this page for Hyundai Europe only. Kia and Genesis use other constants and
aren't offered.

| Step | What the app does |
|---|---|
| Sign-in | Steps 1 to 4 of [Sign-in](#sign-in), with the password encrypted by the platform's RSA (`javax.crypto` on Android, Security on iOS). Terms to accept and the fingerprint gate each have their own message. |
| Older sign-in | Not implemented. The app doesn't fall back to the unsigned `/domain/api` sign-in when the gate rejects it. |
| Device | A random UUID per sign-in, as HKC does when it can't register a device. The app doesn't register for push notifications. |
| Stored session | The seven CCI tokens, the vehicle API token and its expiry, and the device ID, encrypted on the device. Never the password, and never the PIN. |
| Refresh | Six minutes before the vehicle API token expires, or after a `401`, `7501`, or "Token is expired". The app stores the rotated CCI tokens before it uses them. A rejected refresh signs the owner out. |
| Vehicles | Every car in the account. Electric and plug-in hybrid cars (`EV`, `PHEV`, and `PE`) get battery, charge limits, and commands. Other cars show cockpit, location, and climate status only, with no commands. |
| Status | The CCS2 status for every car, as HKC does. For an older car, `5031` or an empty answer falls back to `status/latest`. One status read serves all sections for 5 seconds. Times without a zone are read as Central European time. |
| Charge history | Not available. |
| Commands | Climate start and stop, charge start and stop, charge limits, and requests for fresh battery or position. No lock, unlock, horn, or lights. |
| PIN | Asked for in a sheet when a CCS2 car's command needs a control token. The token stays in memory for up to 10 minutes. The app stops asking when one more wrong PIN would lock it. The count is kept in memory only. |
| Command outcome | The notification records. Requests for fresh status are confirmed by reading the car's state again. |

### Where HKC and evcc disagree

| Question | HKC | evcc or bluelinky | The app |
|---|---|---|---|
| Stamp time | Seconds | Milliseconds | Milliseconds |
| `expiresTime` of the vehicle API token | Lifetime in seconds | Unix time | A value of 1,000,000,000 or more is a Unix time; a smaller one is a lifetime |
| Status endpoint | CCS2 for every car | Chosen by the CCS2 flag, with a CCS2 fallback on `5031` (evcc) | CCS2 first, then `status/latest` for older cars |
| Older cars' status path | Not used | `v1` (evcc), `v2` (bluelinky) | `v2` |
| Control token | CCS2 commands only | Every command (bluelinky) | CCS2 commands only |
