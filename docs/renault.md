# Renault, Dacia, and Alpine

These three brands share Gigya for sign-in and one Kamereon gateway. Payloads resemble
[Nissan's](./nissan-endpoints.md) because both use Kamereon car adapters.

Everything here is [verified](./README.md#verified-and-unverified) only where marked; most details come from
[renault-api](https://github.com/hacf-fr/renault-api) and are **unverified**.

## Hosts and keys

| Name | URL |
|---|---|
| Gigya | `https://gigya-prod-eu1.renaultgroup.com` |
| Kamereon gateway | `https://api-wired-prod-1-euw1.wrd-aws.com` |
| MyRenault API | `https://apis.renault.com/myr/api/v1` |

Two public keys are required (taken from renault-api's `const.py`):

| Key | Sent as | Source |
|---|---|---|
| Gigya API key | `APIKey` form/query param (`apiKey` on `accounts.webSdkBootstrap`) | renault-api `GIGYA_KEY_EU` |
| Kamereon API key | `apikey` header | renault-api `KAMEREON_APIKEY` |

The Gigya host and key are verified (invalid credentials return the expected wrong-credentials error).

### Country

Every gateway call requires a `country` parameter. The app hardcodes `FR`, which is expected to work across Europe, so it
doesn't prompt the user for a country.

## Sign-in

### 1. Gigya session

```
POST https://gigya-prod-eu1.renaultgroup.com/accounts.login
Content-Type: application/x-www-form-urlencoded

loginID=EMAIL&password=PASSWORD&include=data&APIKey=GIGYA_API_KEY
```

Check the JSON `statusCode`, not the HTTP status:

| `statusCode` | `errorDetails` | Meaning |
|---|---|---|
| `200` | | Success — keep `sessionInfo.cookieValue` and `data.personId` |
| `403` | `invalid loginID or password` | Wrong credentials |
| `403` | `Account temporarily locked out` | Too many attempts |
| `403` | `Pending Two-Factor Authentication` | Keep `regToken` and run [Two-factor authentication](#two-factor-authentication) |

`cookieValue` is long-lived — store and reuse it until rejected.

### 2. Gigya JWT

```
POST https://gigya-prod-eu1.renaultgroup.com/accounts.getJWT
Content-Type: application/x-www-form-urlencoded

login_token=COOKIE_VALUE&fields=data.personId,data.gigyaDataCenter&expiration=1800&APIKey=GIGYA_API_KEY
```

- `statusCode` `200` returns `id_token` (30-minute lifetime here; decode `exp` to schedule renewal).
- `Unauthorized user` means `cookieValue` expired — discard it and sign in again.

### 3. Kamereon account

```
GET https://api-wired-prod-1-euw1.wrd-aws.com/commerce/v1/persons/{personId}?country=FR
x-gigya-id_token: JWT
apikey: KAMEREON_API_KEY
Content-Type: application/json
```

```json
{ "personId": "…", "firstName": "…", "lastName": "…",
  "accounts": [{ "accountId": "…", "accountStatus": "ACTIVE", "accountType": "MYRENAULT" }] }
```

Select the account with `accountStatus == "ACTIVE"` and matching `accountType` (`MYRENAULT`, `MYDACIA`, or `MYALPINE`).
One login can hold accounts for multiple brands.

### Headers on data calls

```
x-gigya-id_token: JWT
apikey: KAMEREON_API_KEY
Content-Type: application/json            (application/vnd.api+json on commands)
```

## Two-factor authentication

When `accounts.login` returns `Pending Two-Factor Authentication`, run these `GET` requests against Gigya using query
parameters. All steps after step 1 send `Cookie: gmid=DEVICE_ID`.

| Step | Path | Parameters | Keep |
|---|---|---|---|
| 1 | `/accounts.webSdkBootstrap` | `apiKey` | `gmid` cookie (device ID) |
| 2 | `/accounts.tfa.initTFA` | `APIKey`, `regToken`, `provider=gigyaEmail`, `mode=verify` | `gigyaAssertion` |
| 3 | `/accounts.tfa.email.getEmails` | `APIKey`, `gigyaAssertion` | `emails[0].id` |
| 4 | `/accounts.tfa.email.sendVerificationCode` | `APIKey`, `gigyaAssertion`, `emailID` | `phvToken` (triggers email) |
| 5 | `/accounts.tfa.email.completeVerification` | `APIKey`, `gigyaAssertion`, `phvToken`, `code` | `providerAssertion` |
| 6 | `/accounts.tfa.finalizeTFA` | `APIKey`, `gigyaAssertion`, `providerAssertion`, `regToken` | |
| 7 | `/accounts.finalizeRegistration` | `APIKey`, `regToken`, `include=profile,data`, `includeUserInfo=true` | |

Each step returns `statusCode` `200` on success. Step 5 returns `Wrong verification code` or `Maximum allowed tries
exceeded` on failure. After step 7, `accounts.login` succeeds.

## Vehicle list

```
GET https://apis.renault.com/myr/api/v1/accounts/{accountId}/connected-vehicles?country=FR
```

```json
{ "vehicleLinks": [{
  "vin": "…",
  "vehicleDetails": {
    "model": { "label": "…", "code": "XCB1SE" },
    "energy": { "code": "…" },
    "registrationNumber": "…",
    "registrationCountry": { "code": "…" },
    "assets": [{ "assetType": "…", "viewpoint": "…", "renditions": [{ "resolutionType": "…", "url": "…" }] }]
  },
  "connectedStatus": {
    "connected": true,
    "remoteSecurityProtocol": "…",
    "connectivity": [{ "carGateway": "…", "pairingMethod": "…", "ccsArchitecture": "…", "usageMode": "…", "canArchitecture": "…" }],
    "services": ["…"],
    "applicableFeatures": [{ "featureId": 3001, "status": "…" }]
  }
}] }
```

- `vehicleDetails` can be missing (e.g. a car still being linked to the account).
- `connectedStatus` can be missing or flaky between responses — don't treat its absence as unsupported.
- `vehicleDetails.model.code` determines command support.
- `assets[].renditions[].url` contains car images.
- Active `applicableFeatures` entry `3001` indicates the car reports a charge limit.

## Car data

Base path (`kca` adapter):

```
https://api-wired-prod-1-euw1.wrd-aws.com/commerce/v1/accounts/{accountId}/kamereon/kca/car-adapter/{version}/cars/{vin}/{endpoint}?country=FR
```

| Data | Version and endpoint | Fields |
|---|---|---|
| Battery | `v2/…/battery-status` | `timestamp`, `batteryLevel`, `batteryTemperature`, `batteryAutonomy`, `batteryCapacity`, `batteryAvailableEnergy`, `plugStatus`, `chargingStatus`, `chargingRemainingTime`, `chargingInstantaneousPower` |
| Mileage | `v1/…/cockpit` | `totalMileage`, `fuelAutonomy`, `fuelQuantity` |
| Location | `v1/…/location` | `gpsLatitude`, `gpsLongitude`, `lastUpdateTime` |
| Climate status | `v1/…/hvac-status` | `hvacStatus` (`on`, `off`), `internalTemperature`, `socThreshold`, `lastUpdateTime` |
| Charge history | `v1/…/charges?start=2000-01-01&end=2040-12-31` | `charges[]`, same shape as [Nissan](./nissan-endpoints.md#charge-history) |
| Charge schedule | `v1/…/charging-settings` | `mode` (`always`, `scheduled`, `delayed`), `dateTime`, `startDateTime` / `delay` (delayed only), `schedules[]` |

Responses are JSON:API (`data.attributes`). Errors use `{"errors":[{"errorCode":"…"}]}`; `err.func.*` codes come from the
car side (e.g. `err.func.wired.forbidden`).

Differences from Nissan:

- Battery timestamp is `timestamp`, not `lastUpdateTime`.
- `chargingInstantaneousPower` is kW except on Zoé phase 1 (`X101VE`), which reports watts. Values `> 1000` are also
  treated as watts.
- `chargeDuration` is minutes on most models; the app prefers start/end timestamps when available.
- Cockpit is `v1`, battery is `v2`.

### Charging status values

| `chargingStatus` | Meaning |
|---|---|
| `0` | Not charging |
| `0.1` | Waiting for schedule |
| `0.2` | Charge ended |
| `0.3` | Waiting for power |
| `0.4` | Charging flap open |
| `1` | Charging |
| `-1` | Charge error |
| `-1.1` | Unavailable |
| `-1.3` | V2G: plugged in, waiting |
| `-1.4` | V2L adapter connected |
| `-1.5` | V2G: discharging to grid |
| `-1.6` | V2G: charging |
| Other negative | Error or unavailable |

`plugStatus` `1` = plugged in. `chargingStatus <= -1.3` = discharge session.

### Charge limit

```
GET …/commerce/v1/accounts/{accountId}/kamereon/kcm/v1/vehicles/{vin}/ev/soc-levels?country=FR
```

Uses the `kcm` adapter and `vehicles` segment. Returns a flat object with `socTarget` (1–100) and
`lastEnergyUpdateTimestamp`.

| Response | Meaning |
|---|---|
| `200` with valid `socTarget` | Current limit |
| `4xx` (except `408`/`429`) or missing `socTarget` | Not supported |
| `5xx`, `408`, `429`, network error | Transient failure |

### Vehicle-to-grid sessions

```
GET https://api-wired-prod-1-euw1.wrd-aws.com/wired/lkcd/v1/accounts/{accountId}/lkcd/vss/v1/cars/{vin}/sessions?country=FR&start=2000-01-01&end=2040-12-31
```

```json
{ "_embedded": { "sessions": [{
  "startDateTime": "…", "endDateTime": "…",
  "totalSessionDuration": 0, "smartChargeSessionDuration": 0, "nonSmartChargeSessionDuration": 0,
  "totalEnergyRecovered": 0.0, "energyDischarged": 0.0, "energyMobility": 0.0,
  "smartEnergyRecovered": 0.0, "nonSmartEnergyRecovered": 0.0,
  "sessionStartBatteryLevel": 0, "sessionEndBatteryLevel": 0,
  "socMinReachedDateTime": "…", "status": "…"
}] } }
```

Durations are seconds; energies are kWh. `energyMobility` is energy charged minus energy discharged.

## Commands

All commands are `POST` with `Content-Type: application/vnd.api+json`. A response matching `type` with an `id` only means
accepted, not completed.

### Climate

```
POST …/kamereon/kca/car-adapter/v1/cars/{vin}/actions/hvac-start?country=FR

{"data":{"type":"HvacStart","attributes":{"action":"start","targetTemperature":21}}}
```

Stop uses `{"action":"stop"}` or `{"action":"cancel"}` depending on model:

| Action | Models |
|---|---|
| `stop` | Mégane E-Tech, Renault 5, Alpine A290, Dacia Spring, Scénic E-Tech (`XCB1SE`) |
| `cancel` | Renault 4, Master E-Tech, Zoé phase 1 |

The gateway accepts the wrong action without error, so the app sends `stop` then `cancel` and confirms via climate
status.

### Charge pause and resume

```
POST …/commerce/v1/accounts/{accountId}/kamereon/kcm/v1/vehicles/{vin}/charge/pause-resume?country=FR

{"data":{"type":"ChargePauseResume","attributes":{"action":"pause"}}}
```

| Model code | Car | Start | Stop |
|---|---|---|---|
| `XBG1VE` | Dacia Spring (1st gen) | `pause-resume` (`resume`) | `pause-resume` (`pause`) |
| `XBG2VE` | Dacia Spring MY25 | `ev/settings` (disables programs) | None (`err.func.wired.forbidden`) |
| `X102VE` | Zoé phase 2 | `kca` `actions/charging-start` | `pause-resume` (`pause`) |

## App behaviour

`:providers:renault` handles all three brands; the brand only picks the `accountType`.

| Area | Behaviour |
|---|---|
| Sign-in | `accounts.login`. `403101` starts email 2FA, `403042` = wrong password, `403120` = locked. |
| Email 2FA | Runs the 7 steps in [Two-factor authentication](#two-factor-authentication) with `gmid`. Re-calls `accounts.login` if `finalizeRegistration` omits a session (password stays in memory only until complete). |
| Account | First `ACTIVE` account matching `MYRENAULT`, `MYDACIA`, or `MYALPINE`. |
| Stored session | Encrypted Gigya `cookieValue`, `personId`, and `accountId`. Never the password. |
| JWT | 1,800 s lifetime, refreshed 60 s before `exp` or once on `401`. `Unauthorized user`, `401`, or `403` on `getJWT` signs the user out. |
| Car data | Reads battery (`v2`), cockpit, location, climate, charge history, and charge limit as in [Car data](#car-data). |
| Unsupported | `403`, `err.func.wired.forbidden`, `err.func.403`, `err.tech.501`, or `err.func.wired.methodNotAllowed`. |
| Confirmation | No action status endpoint exists, so the app polls vehicle state after commands. |

Command availability follows renault-api's `models.py` (unknown model codes get the defaults):

| Command | Default | Exceptions |
|---|---|---|
| Start climate | `kca` `actions/hvac-start`, 17–27 °C | Excluded on `XHN1ML`, `XHN1SU`, `XJA1VP`, `XJA2VP`, `XJB2CP`, `XJB2SU`, `XJF2BI` |
| Stop climate | `actions/hvac-start` (`stop`, then `cancel`) | Excluded on `X071VE`, `XFK1EV`, `XJF2BI` |
| Start charge | `kca` `actions/charging-start` | `kcm` `charge/start` on `X071VE` / `XCB1VE`; `pause-resume` (`resume`) on `XBG1VE`. Excluded where `ev/settings` is required or unsupported. |
| Stop charge | `kca` `actions/charging-start` (`stop`) | `pause-resume` (`pause`) on `X102VE` / `XBG1VE`. Excluded where unsupported. |
| Horn and lights | `kca` `actions/horn-lights` (`horn` / `lights`) | Excluded on unsupported models (e.g. `XBG1VE`, `X102VE`) |
| Refresh location | `kca` `actions/refresh-location` | None |
| Refresh battery / climate | Not offered | No endpoint listed in renault-api |
| Set charge limit | Not offered | Write support for `soc-levels` is unknown |

Charge commands are enabled only for `ELEC`, `ELECX`, `PHEV`, or cars with no `energy` code. The app avoids `ev/settings`
to start charging because it permanently disables scheduled charge programs.

## Quota

The gateway rate-limits per account (exact cap unknown). Cache `cookieValue` and JWTs, avoid unnecessary polling, and
treat `429` as temporary.
