# Hyundai (Bluelink Europe)

Hyundai's European Bluelink service uses its own auth flow and vehicle API (separate from Kamereon).

Everything here is [unverified](./README.md#verified-and-unverified), compiled from:

- [hyundai_kia_connect_api](https://github.com/Hyundai-Kia-Connect/hyundai_kia_connect_api) (HKC)
- [evcc](https://github.com/evcc-io/evcc)
- [bluelinky](https://github.com/Hacksore/bluelinky) (where it differs)

## Hosts

| Name | URL | Use |
|---|---|---|
| Identity | `https://idpconnect-eu.hyundai.com` | Sign-in pages and password encryption key |
| CCI | `https://cci-api-eu.hyundai.com` | Code exchange, vehicle API token exchange, refresh |
| Vehicle API | `https://prd.eu-ccapi.hyundai.com:8080` | Vehicles, status, location, commands, PIN, records |

## Constants

Values Hyundai rotates with OneApp releases live in
`providers/hyundai/src/commonMain/kotlin/dev/davwheat/kamereonbrowser/providers/hyundai/HyundaiConstants.kt`:

| Constant | Value / form | Source |
|---|---|---|
| OneApp client ID | `4f4953b5-02e1-4dbc-8599-87e983ee1be5` | HKC `ONEAPP_CLIENT_ID`, evcc `cci.go` |
| Redirect URI | `https://oneapp.hyundai.com/redirect` | HKC `ONEAPP_REDIRECT_URI` |
| Package ID (`client-id`) | `com.hyundai.oneapp.eu` | HKC `CCI_PACKAGE_ID` |
| App identity headers | `HyundaiEU`, `1.4.0`, `android`, `14`, `SM-S918B`, `FCM` | HKC `cci_fingerprint.py` |
| Fingerprint key pieces | Three strings from Android OneApp 1.4.0 | HKC `cci_fingerprint.py` `_FINGERPRINT_KEYS["Hyundai"]` |
| CCSP service ID | `6d477c38-3ca4-4cf3-9557-2a1929a94654` | HKC `CCSP_SERVICE_ID`, evcc `bluelink.go` |
| CCSP application ID | `014d2225-8495-4735-812d-2616334fd15d` | HKC `APP_ID`, evcc `bluelink.go` |
| Stamp key (CFB) | 50-byte Base64 value | HKC `CFB`, evcc `Cfb` |
| User agents | `okhttp/4.12.0` (CCI), `okhttp/3.12.0` (vehicle API), Chrome WebView ending `_CCS_APP_AOS` (identity) | HKC |

MIT notices for HKC, evcc, and bluelinky are bundled in `app/ui/src/commonMain/composeResources/files/licenses/`.

## Sign-in

### 1. Authorisation page and password key

```
GET https://idpconnect-eu.hyundai.com/auth/api/v2/user/oauth2/authorize?response_type=code&client_id=CLIENT_ID&redirect_uri=REDIRECT_URI&lang=en&state=ccsp&country=de
GET https://idpconnect-eu.hyundai.com/auth/api/v1/accounts/certs
```

Follow redirects on the first request and keep cookies. A response containing `abusing` or redirecting to
`/error?status=400` means Hyundai's WAF blocked the request.

The second request returns the RSA public key in `retValue`: `kid`, modulus `n`, and exponent `e` (Base64url).

### 2. Password

```
POST https://idpconnect-eu.hyundai.com/auth/account/signin
Content-Type: application/x-www-form-urlencoded

client_id=CLIENT_ID&encryptedPassword=true&password=ENCRYPTED_PASSWORD&redirect_uri=REDIRECT_URI&scope=&nonce=&state=ccsp&username=EMAIL&connector_session_key=&kid=KID&_csrf=
```

Encrypt the password with RSA PKCS #1 v1.5 using the key from step 1, formatted as lowercase hex. Do not follow the
redirect — inspect `Location`:

| `Location` contains | Meaning |
|---|---|
| `code=` | Success (extract authorisation code) |
| `error` (invalid credentials) | Wrong email or password |
| `/web/v1/user/authorization` | New terms must be accepted in the Bluelink app |
| `authorize` | Returned to sign-in page (treated as wrong credentials by HKC) |

Some accounts only check the first 20 characters of a password (HKC #1979). The app sends it as typed.

### 3. CCI tokens

```
POST https://cci-api-eu.hyundai.com/auth/v1/token?code=CODE
```

Every CCI request includes app identity headers (`client-id`, `client-name`, `client-version`, `client-os-code`,
`client-os-version`, `client-device-id`, `client-device-model`, `client-notification-provider-type`), `locale`,
`timezone`, `App-Request-Id`, `X-Brand: Hyundai`, `X-Region: eu`, and:

- `X-Timestamp`: Unix epoch time in milliseconds.
- `X-Fingerprint`: lowercase hex HMAC-SHA256. Key = app identity (package ID, client name, version, OS code) + the three
  key pieces. Message = same identity + OS version + timestamp + request body with ASCII whitespace stripped. See HKC
  `cci_fingerprint.py` for exact order.

Response contains seven tokens: `accessToken`, `refreshToken`, `exchangeableAccessToken`, `exchangeableRefreshToken`,
`nonCcsToken`, `nonCcsRefreshToken`, and `idToken`.

### 4. Vehicle API token

```
POST https://cci-api-eu.hyundai.com/auth/v1/token-exchange?serviceType=CCS
authorization: Bearer ACCESS_TOKEN
Authentication: NON_CCS_TOKEN
exchangeable-token: EXCHANGEABLE_ACCESS_TOKEN
non-ccs-token: NON_CCS_TOKEN
```

`accessToken` is used for the vehicle API. `expiresTime` is treated as seconds in HKC and Unix time in evcc.

### Refresh

```
POST https://cci-api-eu.hyundai.com/auth/v2/token-refresh
Content-Type: application/json

{"accessToken": …, "refreshToken": …, …}
```

Send all seven CCI tokens; compute `X-Fingerprint` over the body. Any token may rotate, and `Set-Cookie: t=…` can carry a
new exchangeable token. Error `4111` means the refresh token expired and the user must sign in again.

### Fingerprint gate

Outdated app identity or key pieces trigger codes `9035`, `9036`, or `9037`. HKC and evcc fall back once to the older
unsigned `/domain/api` sign-in.

## Vehicle API

### Headers

| Header | Value |
|---|---|
| `Authorization` | `Bearer` + vehicle API token |
| `ccsp-service-id` | CCSP service ID |
| `ccsp-application-id` | CCSP application ID |
| `ccsp-device-id` | Device ID |
| `Stamp` | Base64 of `APPLICATION_ID:TIME` XORed byte-by-byte with stamp key |
| `Ccuccs2protocolsupport` | Car's `ccuCCS2ProtocolSupport` flag (`0` or `1`) |
| `User-Agent` | `okhttp/3.12.0` |

evcc and bluelinky encode stamp time in milliseconds; HKC uses seconds.

Responses wrap data with `retCode` (`S` or `F`), `resCode`, `resMsg`, and `msgId` for commands.

### Endpoints

All paths are on the vehicle API host. `ID` is `vehicleId`, not the VIN.

| Request | Content |
|---|---|
| `GET /api/v1/spa/vehicles` | Vehicles (`vehicleId`, `vin`, `nickname`, `vehicleName`, `type`, `year`, `ccuCCS2ProtocolSupport`) |
| `GET /api/v1/spa/vehicles/ID/ccs2/carstatus/latest` | Cached CCS2 status (battery, range, charging, climate, doors, location) |
| `GET /api/v2/spa/vehicles/ID/status/latest` | Cached legacy `vehicleStatus` (evcc uses `v1`) |
| `GET /api/v1/spa/vehicles/ID/location/park` | Last parked location |
| `GET /api/v1/spa/vehicles/ID/ccs2/carstatus` | Request fresh CCS2 status |
| `GET /api/v1/spa/vehicles/ID/status`, `…/location` | Request fresh legacy status / location |
| `GET /api/v1/spa/notifications/ID/records` | Recent command outcomes |

### Commands

| Command | CCS2 | Legacy |
|---|---|---|
| Start climate | `POST /api/v2/spa/vehicles/ID/ccs2/control/temperature` (`command: "start"`, `hvacTemp`) | `POST /api/v1/spa/vehicles/ID/control/temperature` (`action: "start"`, hex `tempCode`) |
| Stop climate | Same path (`command: "stop"`) | Same path (`action: "stop"`) |
| Start / stop charge | `POST /api/v2/spa/vehicles/ID/ccs2/control/charge` (`command: "start"` / `"stop"`) | `POST /api/v1/spa/vehicles/ID/control/charge` (`action`, `deviceId`) |
| Set charge limits | `POST /api/v1/spa/vehicles/ID/charge/target` (`targetSOClist`: `0` DC, `1` AC) | Same |

Climate range: 14–31.5 °C in 0.5 °C steps. Legacy cars encode it as the hex step index followed by `H` (HKC
`ApiImplType1.py`). Charge limits: 50–100% in 10% steps.

HKC attaches `AuthorizationCCSP` (control token) only to CCS2 climate/charge commands; bluelinky sends it on all cars. This
app follows HKC.

### PIN and control token

```
PUT https://prd.eu-ccapi.hyundai.com:8080/api/v1/user/pin?token=
Content-Type: application/json

{"deviceId": DEVICE_ID, "pin": PIN}
```

A valid PIN returns `controlToken` and `expiresTime` (~10 minutes). Wrong PINs return `isMatched: false` and
`remainCountOnFailedInfo.remainCount`, or `resCode: 4003`. HKC notes the PIN locks after five wrong attempts
(`remainCount` counts down from 4). `4032` means the control token expired.

### Command outcomes

Commands return a `msgId`. Match it against `recordId` in `/notifications/ID/records` and read `result`: `success`,
`fail`, `non-response`, or empty while pending. Fresh-status requests don't appear in records.

## Quotas

Hyundai enforces daily per-account request limits (`resCode` `5091` = "Exceeds number of requests"). Refresh commands wake
the car's modem and count heaviest. evcc limits password sign-ins to once per 15 minutes after a rejected refresh.

## Rotation risk

When Hyundai drops support for the OneApp build in `HyundaiConstants.kt`, sign-in and refresh fail with `9035`, `9036`, or
`9037`, and the app shows `"Hyundai changed its sign-in. Update this app and try again."`

To update:

1. Check latest `cci_fingerprint.py` and `KiaUvoApiEU.py` in HKC, plus `vehicle/bluelink/cci.go` and `vehicle/bluelink.go`
   in evcc.
2. Copy updated values and source comments into `HyundaiConstants.kt`.
3. If the fingerprint input order changed, update `CciFingerprint` in `HyundaiSigning.kt` and vectors in
   `HyundaiSigningTest.kt`.
4. Run `:providers:hyundai` tests on Android and iOS.

## App behaviour

`:providers:hyundai` covers Hyundai Europe only (not Kia or Genesis).

| Area | Behaviour |
|---|---|
| Sign-in | Steps 1–4 of [Sign-in](#sign-in) using platform RSA (`javax.crypto` / Security). Dedicated errors for terms and fingerprint gate. |
| Legacy sign-in | Not implemented (no fallback to unsigned `/domain/api`). |
| Device ID | Random UUID per sign-in; no push registration. |
| Stored session | Encrypted CCI tokens, vehicle API token + expiry, and device ID. Never password or PIN. |
| Refresh | 6 minutes before expiry, or on `401`, `7501`, or `"Token is expired"`. Persists rotated tokens before use. Rejected refresh signs out. |
| Vehicles | Lists all cars. `EV`, `PHEV`, and `PE` get battery, charge limits, and commands; others show cockpit, location, and climate only. |
| Status | Tries CCS2 first; falls back to `status/latest` for legacy cars on `5031` or empty response. Shared across sections for 5 s. Naive timestamps parsed as CET. |
| Charge history | Not supported. |
| Commands | Climate start/stop, charge start/stop, charge limits, refresh battery/location. No lock/unlock or horn/lights. |
| PIN | Prompted in a sheet when a CCS2 command needs a control token. Kept in memory for ~10 min. Stops prompting when one wrong attempt would lock it (count in memory only). |
| Confirmation | Polls notification records; refresh commands confirm by re-reading car state. |

### Differences across sources

| Question | HKC | evcc / bluelinky | This app |
|---|---|---|---|
| Stamp time | Seconds | Milliseconds | Milliseconds |
| `expiresTime` | Lifetime (s) | Unix time | `>= 1,000,000,000` treated as Unix time, else lifetime |
| Status endpoint | CCS2 always | Flag-based, CCS2 fallback on `5031` (evcc) | CCS2 first, then `status/latest` for legacy cars |
| Legacy status path | Unused | `v1` (evcc), `v2` (bluelinky) | `v2` |
| Control token | CCS2 only | All commands (bluelinky) | CCS2 only |
