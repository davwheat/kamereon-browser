# Renault, Dacia, and Alpine

The three brands share one sign-in (Gigya) and one gateway to Kamereon. The car data has the same shape as on the Nissan side,
because both sides front the same Kamereon car adapter.

**Everything in this page is marked Client:** it comes from the source of another client that uses these calls in production, and
from the tables of the open-source [renault-api](https://github.com/hacf-fr/renault-api) project. Nothing here was checked against a server for these notes.

## Hosts and keys

| Name | URL |
|---|---|
| Gigya | `https://gigya-prod-eu1.renaultgroup.com` |
| Kamereon gateway | `https://api-wired-prod-1-euw1.wrd-aws.com` |
| MyRenault API | `https://apis.renault.com/myr/api/v1` |

Two keys are required. Their values aren't recorded here. renault-api publishes
the values per country in its constants file.

| Key | Sent as |
|---|---|
| Gigya API key | The form or query field `APIKey` (`apiKey` on `accounts.webSdkBootstrap`) |
| Kamereon API key | The header `apikey` |

A production client sends `country=FR` on every gateway call, whatever the owner's country.

## Sign-in

### 1. Gigya session

```
POST https://gigya-prod-eu1.renaultgroup.com/accounts.login
Content-Type: application/x-www-form-urlencoded

loginID=EMAIL&password=PASSWORD&include=data&APIKey=GIGYA_API_KEY
```

Read the result from the JSON field `statusCode`, not from the HTTP status.

| `statusCode` | `errorDetails` | Meaning |
|---|---|---|
| `200` | | Success. Keep `sessionInfo.cookieValue` and `data.personId`. |
| `403` | `invalid loginID or password` | Wrong credentials |
| `403` | `Account temporarily locked out` | Too many attempts |
| `403` | `Pending Two-Factor Authentication` | Keep `regToken` and run the [two-factor steps](#two-factor-authentication). |

The `cookieValue` is long-lived. Store it and reuse it until Gigya rejects it.

### 2. Gigya JWT

```
POST https://gigya-prod-eu1.renaultgroup.com/accounts.getJWT
Content-Type: application/x-www-form-urlencoded

login_token=COOKIE_VALUE&fields=data.personId,data.gigyaDataCenter&expiration=1800&APIKey=GIGYA_API_KEY
```

- Success: `statusCode` `200` with `id_token`. The token lasts `expiration` seconds (30 minutes here). Decode its `exp` claim to know
  when to renew it.
- `errorDetails` `Unauthorized user`: the `cookieValue` has expired. Discard it and sign in again.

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

Pick the account whose `accountStatus` is `ACTIVE` and whose `accountType` matches the brand: `MYRENAULT`, `MYDACIA`, or
`MYALPINE`. One person can have one account of each type.

### Headers on data calls

```
x-gigya-id_token: JWT
apikey: KAMEREON_API_KEY
Content-Type: application/json            (application/vnd.api+json on commands)
```

## Two-factor authentication

When `accounts.login` answers `Pending Two-Factor Authentication`, run these calls with the `regToken`. All are `GET` requests on the
Gigya host with query parameters, and all but the first send the header `Cookie: gmid=DEVICE_ID`.

| Step | Path | Parameters | Keep from the response |
|---|---|---|---|
| 1 | `/accounts.webSdkBootstrap` | `apiKey` | The `gmid` cookie: the device ID |
| 2 | `/accounts.tfa.initTFA` | `APIKey`, `regToken`, `provider=gigyaEmail`, `mode=verify` | `gigyaAssertion` |
| 3 | `/accounts.tfa.email.getEmails` | `APIKey`, `gigyaAssertion` | `emails[0].id` |
| 4 | `/accounts.tfa.email.sendVerificationCode` | `APIKey`, `gigyaAssertion`, `emailID` | `phvToken`. Gigya emails a code to the owner. |
| 5 | `/accounts.tfa.email.completeVerification` | `APIKey`, `gigyaAssertion`, `phvToken`, `code` | `providerAssertion` |
| 6 | `/accounts.tfa.finalizeTFA` | `APIKey`, `gigyaAssertion`, `providerAssertion`, `regToken` | |
| 7 | `/accounts.finalizeRegistration` | `APIKey`, `regToken`, `include=profile,data`, `includeUserInfo=true` | |

Each response carries `statusCode` `200` on success. Step 5 fails with `errorDetails` `Wrong verification code` or
`Maximum allowed tries exceeded`. After step 7, `accounts.login` succeeds.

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

- `vehicleDetails` can be missing, for example on a car that is still being attached to the account.
- `connectedStatus` can be missing, for example on a combustion car with no connectivity, and it sometimes disappears from one
  response to the next. Don't treat its absence as "feature not supported".
- `vehicleDetails.model.code` is the model code. It decides which commands work.
- `assets[].renditions[].url` are the car images.
- `applicableFeatures` with `featureId` `3001` activated means that the car reports its charge limit.

## Car data

Base path for the car adapter (`kca`):

```
https://api-wired-prod-1-euw1.wrd-aws.com/commerce/v1/accounts/{accountId}/kamereon/kca/car-adapter/{version}/cars/{vin}/{endpoint}?country=FR
```

| Data | Version and endpoint | Fields |
|---|---|---|
| Battery | `v2/…/battery-status` | `timestamp`, `batteryLevel`, `batteryTemperature`, `batteryAutonomy`, `batteryCapacity`, `batteryAvailableEnergy`, `plugStatus`, `chargingStatus`, `chargingRemainingTime`, `chargingInstantaneousPower` |
| Mileage | `v1/…/cockpit` | `totalMileage`, `fuelAutonomy`, `fuelQuantity` |
| Location | `v1/…/location` | `gpsLatitude`, `gpsLongitude`, `lastUpdateTime` |
| Climate status | `v1/…/hvac-status` | `hvacStatus` (`on`, `off`), `internalTemperature`, `socThreshold`, `lastUpdateTime` |
| Charge history | `v1/…/charges?start=2000-01-01&end=2040-12-31` | `charges[]`, with the same fields as on the [Nissan side](./nissan-endpoints.md#charge-history) |
| Charge schedule | `v1/…/charging-settings` | `mode` (`always`, `scheduled`, `delayed`), `dateTime`, `startDateTime` and `delay` (delayed mode only), `schedules[]` with one `{startTime, duration}` object or `null` per weekday |

Responses are JSON:API (`data.attributes`). Errors are `{"errors":[{"errorCode":"…"}]}`; codes that contain `err.func` are
functional errors from the car side, for example `err.func.wired.forbidden`.

Differences from Nissan:

- The battery timestamp is `timestamp`, not `lastUpdateTime`.
- `chargingInstantaneousPower` exists. One client divides it by 1,000 to show kW.
- The cockpit is `v1`, and the battery is `v2`.

### Charging status values

| `chargingStatus` | Meaning |
|---|---|
| `0` | Not charging |
| `0.1` | Waiting for a scheduled charge |
| `0.2` | Charge ended |
| `0.3` | Waiting for the current charge |
| `1` | Charging |
| `-1.3`, `-1.5`, `-1.6` | Vehicle-to-grid |
| `-1.4` | Vehicle-to-load |
| Other negative values | Error or unavailable |

`plugStatus` `1` means plugged in. Any `chargingStatus` at or under `-1.3` is a discharge session.

### Charge limit

```
GET …/commerce/v1/accounts/{accountId}/kamereon/kcm/v1/vehicles/{vin}/ev/soc-levels?country=FR
```

Note the `kcm` adapter and the `vehicles` path segment. The response is a flat object with `socTarget` (an integer from 1 to 100)
and `lastEnergyUpdateTimestamp`.

| Answer | Meaning |
|---|---|
| `200` with a valid `socTarget` | The limit set in the car |
| `4xx` other than `408` and `429`, or `200` without a valid `socTarget` | The car doesn't report a limit |
| `5xx`, `408`, `429`, or a network failure | Temporary: draw no conclusion |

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

Durations are in seconds, and energies are in kWh. `energyMobility` is the energy charged minus the energy discharged.

## Commands

All are `POST` requests with `Content-Type: application/vnd.api+json`. A command is accepted when the response has the same `type` and an `id`.

### Climate

```
POST …/kamereon/kca/car-adapter/v1/cars/{vin}/actions/hvac-start?country=FR

{"data":{"type":"HvacStart","attributes":{"action":"start","targetTemperature":21}}}
```

To stop, send `{"data":{"type":"HvacStart","attributes":{"action":"stop"}}}` or the same with `cancel`. Which one works depends on the model:

| Action | Models |
|---|---|
| `stop` | Mégane E-Tech, Renault 5, Alpine A290, Dacia Spring, Scénic E-Tech (`XCB1SE`, checked on a car in November 2026) |
| `cancel` | Renault 4, Master E-Tech, Zoé phase 1 |

**The API accepts the wrong action and does nothing.** On a Scénic, `cancel` returned an action ID and the climate kept running. An
accepted command therefore proves nothing. Send `stop` and then `cancel` every time.

### Charge pause and resume

```
POST …/commerce/v1/accounts/{accountId}/kamereon/kcm/v1/vehicles/{vin}/charge/pause-resume?country=FR

{"data":{"type":"ChargePauseResume","attributes":{"action":"pause"}}}
```

`action` is `pause` or `resume`. Support by model code:

| Model code | Car | Start | Stop |
|---|---|---|---|
| `XBG1VE` | Dacia Spring, first generation | `pause-resume` with `resume` | `pause-resume` with `pause` |
| `XBG2VE` | Dacia Spring MY25 | `ev/settings` (turn the programs off) | None: `pause-resume` answers `err.func.wired.forbidden` |
| `X102VE` | Zoé phase 2 | `kca` `actions/charging-start` | `pause-resume` with `pause` |

None of these was checked on a car.

## Quota

The gateway limits the number of calls per account. No source gives a figure for this quota. Cache the
Gigya `cookieValue` and the JWT, don't poll in the background more often than needed, and treat `429` as temporary.
