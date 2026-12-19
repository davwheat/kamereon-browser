# Nissan endpoints

Every request uses the headers in [Nissan sign-in](./nissan-auth.md#headers-on-data-calls). Marks such as **Live** and **APK** are
explained in the [overview](./README.md#how-reliable-each-statement-is).

Host abbreviations: `BFF` is `https://nci-bff-web-prod.apps.eu2.kamereon.io/bff-web`, `CAR` is
`https://alliance-platform-caradapter-prod.apps.eu2.kamereon.io/car-adapter`, `USER` is
`https://alliance-platform-usersadapter-prod.apps.eu2.kamereon.io/user-adapter`, and `POLL` is
`https://alliance-platform-action-status-polling-prod.apps.eu2.kamereon.io`.

## Response format

- Responses are JSON:API: `{"data":{"type":"…","id":"VIN","attributes":{…}}}`. The fields in this page are the content of `attributes`. (Live)
- Errors: `{"errors":[{"status":"Forbidden","code":"403","title":"security.access","detail":"Access is denied for this resource"}]}`. (Live)
  An unknown bff-web route answers a plain Spring error object with `timestamp`, `status`, `error`, and `path`. (Live)
- Any field can be missing. The same car returns different field sets at different times. See [Nissan vehicles](./nissan-vehicles.md).

## Summary

| Data | Request | Source |
|---|---|---|
| User ID | `GET USER/v1/users/current` | Live |
| Vehicles | `GET BFF/v1/users/{userId}/vehicle` | APK, Live |
| Vehicles | `GET BFF/v5/users/{userId}/cars` | Client, Live |
| Garage | `GET BFF/v1/users/garage` | APK |
| Battery | `GET BFF/v3/cars/{vin}/battery-status?canGen=CAN_GENERATION` | APK, Live |
| Battery, older cars | `GET CAR/v1/cars/{vin}/battery-status` | Client. `500` on a `C1A_HS EVO` car (Live). |
| Battery, other | `GET CAR/v2/cars/{vin}/battery-status` | Live: `200` with a different field set, not recorded. |
| Mileage | `GET CAR/v2/cars/{vin}/cockpit` | APK, Live |
| Location | `GET CAR/v1/cars/{vin}/location` | APK, Live |
| Climate status | `GET CAR/v1/cars/{vin}/hvac-status` | APK, Live |
| Charge history | `GET BFF/v1/cars/{vin}/charges?start=YYYYMMDD&end=YYYYMMDD` | APK, Live |
| Charge history | `GET CAR/v1/cars/{vin}/charges?start=YYYY-MM-DD&end=YYYY-MM-DD` | Client, Live |
| Charge summaries | `GET BFF/v1/cars/{vin}/charge-history?type=month&start=YYYYMM&end=YYYYMM` | APK |
| Charge limit | `GET BFF/v1/cars/{vin}/minimum-charge-limit` | APK. `403` on the Micra (Live), `200` on a ZE2 Leaf (Reported). |
| Charge mode | `GET CAR/v1/cars/{vin}/charge-mode` | Live: `200`, fields not recorded. |
| Charge schedule | `GET CAR/v1/cars/{vin}/charging-settings` | APK |
| EV settings | `GET CAR/v1/cars/{vin}/ev/settings` | APK |
| Trip history | `GET CAR/v1/cars/{vin}/trip-history?start=YYYY-MM-DD&end=YYYY-MM-DD&type=TYPE` | Client. `403` on the Micra (Live). |
| Lock status | `GET CAR/v1/cars/{vin}/lock-status` | Client. Fields `lockStatus`, `hatchStatus`, `doorStatusFrontLeft`, `doorStatusFrontRight`, `doorStatusRearLeft`, `doorStatusRearRight`; values `locked`, `unlocked`, `open`, `closed`. |
| Action status | `GET POLL/v1/cars/{vin}/actions/status?actionId=ACTION_ID` | APK |
| Action status | `GET CAR/v1/cars/{vin}/actions/status?actionId=ACTION_ID` | Client |

Commands are in [Commands](#commands).

## Vehicle list

### `GET BFF/v1/users/{userId}/vehicle`

The list that the official app uses. Optional query parameters: `vinCount`, `countryCode`. (APK) Both this path and
`BFF/v5/users/{userId}/cars` answered `200` with the same vehicle. (Live)

`data` is an array of vehicles, not a JSON:API resource. Fields (APK; the ones in bold were read live):

```json
{
  "data": [{
    "vin": "…", "uuid": "…",
    "modelCode": "HTB", "modelName": "MICRA", "displayedModelName": "…",
    "modelYear": "…", "versionName": "…", "nickname": "…", "vehicleNickName": "…",
    "pictureURL": "…", "pictureName": "…", "color": "…",
    "brand": "…", "energy": "…", "engine": "…", "gearbox": "…",
    "iceEvFlag": "EV",
    "canGeneration": "C1A_HS EVO",
    "carGateway": "…", "selectedGateway": "…",
    "ccsGen": "1",
    "crossBadged": true,
    "role": "OWNER",
    "registrationNumber": "…", "firstRegistrationDate": "…", "vehicleOwnedSince": "…", "lastSyncDate": "…",
    "privacyMode": "…", "pooStatus": "…",
    "enabledUIDs": ["…"],
    "services": [{ "id": 319, "activationState": "ACTIVATED" }],
    "privacySettings": [{}],
    "ivc": {}, "ivi": {}, "svt": {},
    "hvacTemperature": {}, "seatHeater": {}, "steeringHeat": {}, "sunRoof": {}, "vehicleStatus": {}, "windowStatus": {}
  }],
  "driverSeatPosition": 0,
  "refreshToken": false
}
```

- **`modelCode`, `modelName`, `canGeneration`, `iceEvFlag`, `crossBadged`, `ccsGen`, `services`**: read live.
- `ccsGen` is a string: `"0"`, `"1"`, or `"2"`. (APK, Live)
- A service is active when its `activationState` is `ACTIVATED`. Some responses name the field `state`; accept both. (Live, APK)
  The IDs are listed in [Nissan vehicles](./nissan-vehicles.md#service-ids).
- `pictureURL` is the car image. (APK)

### `GET BFF/v1/users/garage`

Used by the app's garage screens. (APK) Extra headers: `Client-Token: ONEID_ACCESS_TOKEN`, `language`, `countryCode`, `brand: nissan`.

```json
{ "data": { "type": "…", "attributes": { "vehicleList": [{
  "connectedStatus": 0, "vin": "…", "modelCode": "…", "imageUrl": "…", "nickName": "…",
  "ownerShip": "…", "modelName": "…", "isCCS2": true, "isCrossBadged": true
}] } } }
```

## Battery

### `GET BFF/v3/cars/{vin}/battery-status?canGen=CAN_GENERATION`

`canGen` is the vehicle's `canGeneration`, URL-encoded (`C1A_HS EVO` contains a space). This path answered `200` for all three
cars seen: `C1A_HS EVO` (Micra and ZE2 Leaf) and `GEN3` (ZE1 Leaf). (Live, Reported)

All fields that the app's model knows (APK). All numbers are nullable integers, except `chargingStatus`, a nullable float.

| Field | Meaning | Notes |
|---|---|---|
| `lastUpdateTime` | Time of the reading, ISO 8601, UTC | Seen with milliseconds (`…T23:59:12.345Z`) and without (`…T21:12:36Z`). Other clients also report it without seconds. (Live, Reported, Client) |
| `batteryLevel` | State of charge, % | Live |
| `batteryAutonomy` | Range, km | Live. `0` on the ZE1 Leaf, which reports `rangeHvacOn` and `rangeHvacOff` instead. (Reported) |
| `rangeHvacOff`, `rangeHvacOn` | Range without and with climate, km | Reported (ZE1 Leaf only) |
| `batteryTemperature` | °C | Live |
| `plugStatus` | See the following table | Missing on the Micra when unplugged. (Live) |
| `chargingStatus` | See the following table | Live |
| `chargingRemainingTime` | Minutes to the end of the charge | Present on the Micra only when plugged in. (Live) |
| `chargePower` | Level `1` low, `2` standard, `3` fast: not kW | APK. Reported on the ZE1 Leaf. |
| `batteryCapacity` | Inferred: kWh or Wh | Reported (both Leafs) |
| `batteryAvailableEnergy` | Inferred: kWh | Reported (ZE2 Leaf) |
| `batteryBarLevel` | Bars on the Leaf's dashboard gauge | Reported (ZE1 Leaf) |
| `batteryRemainingAmount`, `instantaneousPower`, `vehiclePlugTimestamp`, `vehicleUnplugTimestamp` | Not seen in a response | APK |

`plugStatus` (APK):

| Value | Meaning |
|---|---|
| `0` | Unplugged |
| `1` | Plugged in |
| `-1` | Error |

`chargingStatus` (APK; `0`, `0.3`, and `1` seen live):

| Value | Meaning |
|---|---|
| `0` | Not charging |
| `0.1` | Waiting for a scheduled charge |
| `0.2` | Charge ended |
| `0.3` | Waiting for the current charge (APK name: `CHARGE_STATUS_IN_PROGRESS`). Seen on the Micra plugged in and not drawing power. |
| `0.4` | Charging flap open |
| `1` | Charging |
| `-1` | Error |
| `-1.1` | Unavailable |

The app reports "charging" only when `plugStatus` is `1` and `chargingStatus` is `1`. (APK) When `plugStatus` is missing, any
`chargingStatus` above `0` means that a cable is connected. (Inferred from the live values)

There's no charging power in kW. To show one, estimate it from the energy left to the charge limit and `chargingRemainingTime`.

## Mileage

### `GET CAR/v2/cars/{vin}/cockpit`

| Field | Meaning | Source |
|---|---|---|
| `totalMileage` | Odometer, km | Live |
| `fuelQuantity` | `0` on an EV | Live |
| `fuelAutonomy`, `dueMileage`, `engineOilDrainingRange`, `oilLevel` | Returned by the ZE2 Leaf | Reported |
| `mileage`, `fuelLevel`, `fuelConsumption`, `fuelEconomy`, `fuelLowWarning`, `ecoScore` | In the app's model | APK |

The `v1` path answers `501` on a `C1A_HS EVO` car. (Client)

## Location

### `GET CAR/v1/cars/{vin}/location`

```json
{ "gpsLatitude": 0.0, "gpsLongitude": 0.0, "gpsDirection": 0.0, "vehicleMoving": 0, "lastUpdateTime": "…" }
```

- `404` with the detail "There is no data for this vin" until the car has sent a position. (Live)
- After `POST …/actions/refresh-location`, a later reading answered `200` with `gpsLatitude`, `gpsLongitude`, and `lastUpdateTime`. The
  position wasn't there two minutes after the refresh, and it was there the next day. (Live, Client)
- `403` with an `Unauthorized` status object on the ZE1 Leaf, which has no car finder service. (Reported)

## Climate

### `GET CAR/v1/cars/{vin}/hvac-status`

| Field | Values | Source |
|---|---|---|
| `hvacStatus` | `on`, `off`, `unknown` | Live |
| `internalTemperature` | °C | Live |
| `lastUpdateTime` | ISO 8601 | Live |
| `targetTemperature`, `externalTemperature`, `nextHvacStartDate`, `nextTargetTemperature`, `action` | | APK. `targetTemperature` reported on the ZE2 Leaf. |
| `hvacDisplayClimateMode`, `frontDefrostMode`, `rearDefrostMode`, `steeringHeaterControl`, and the seat fields `frontLeftSeatControl`, `frontRightSeatControl`, `rearLeftSeatControl`, `rearRightSeatControl`, `rearCenterSeatControl`, `thirdLeftSeatControl`, `thirdRightSeatControl` | Integers | APK. Reported on the ZE2 Leaf. |

The Micra returns only the first three fields; the ZE1 Leaf returns `lastUpdateTime` and `hvacStatus`. (Live, Reported)

## Charge history

### `GET BFF/v1/cars/{vin}/charges?start=YYYYMMDD&end=YYYYMMDD`

The app asks for one month at a time. (APK) A wide range such as `20000101` to `20401231` also works. (Live)
The same data is on `CAR/v1/cars/{vin}/charges` with `YYYY-MM-DD` dates. (Live)

```json
{ "charges": [{
  "chargeStartDate": "…", "chargeEndDate": "…",
  "chargeDuration": 0,
  "chargeStartBatteryLevel": 0, "chargeEndBatteryLevel": 0,
  "chargeEnergyRecovered": 0.0
}] }
```

- `404` with the detail "No charge history" for a car that has never charged. Treat it as an empty list. (Live)
- `200` with 42 charges on a ZE2 Leaf. (Reported)
- Units are inferred: `chargeDuration` in minutes, `chargeEnergyRecovered` in kWh.

### `GET BFF/v1/cars/{vin}/charge-history?type=month&start=YYYYMM&end=YYYYMM`

```json
{ "chargeSummaries": [{
  "month": "…", "totalChargesNumber": 0, "totalChargesDuration": 0,
  "totalChargesEnergyRecovered": 0.0, "totalChargesErrors": 0
}] }
```

`type` is `month` or `day`. (APK) Not called live.

## Charge limit and schedules

### `GET BFF/v1/cars/{vin}/minimum-charge-limit`

```json
{ "stopChargingTarget": 80, "notificationTarget": 20 }
```

- `stopChargingTarget` is the state of charge at which charging stops. (Inferred from the name and the app's default of 80)
- The app allows 40 to 100, or 15 to 95 with vehicle-to-load, in steps of 5 on the ZE2 Leaf. (APK)
- `403` on the Micra and the ZE1 Leaf. `200` on the ZE2 Leaf. (Live, Reported)

Set it with `POST BFF/v1/cars/{vin}/actions/minimum-charge`. `target` is a string. (APK)

```json
{"data":{"type":"MinimumCharge","attributes":{"target":"80"}}}
```

### `GET CAR/v1/cars/{vin}/charging-settings`

```json
{ "mode": "…", "dateTime": "…", "schedules": [{
  "id": 1, "activated": true,
  "monday": { "startTime": "…", "duration": 0 }, "tuesday": {}, "wednesday": {}, "thursday": {},
  "friday": {}, "saturday": {}, "sunday": {}
}] }
```

Update with `POST CAR/v2/cars/{vin}/actions/charge-schedule`, type `ChargeSchedule`, attributes `schedules`. (APK)
On Renault, `mode` is `always`, `scheduled`, or `delayed`. (Client)

### `GET CAR/v1/cars/{vin}/ev/settings`

The schedule feature that the APK calls "XDD". `Content-Type: application/json`. (APK)

```json
{
  "lastSettingsUpdateTimestamp": "…", "delegatedActivated": true,
  "chargeModeRq": "…", "chargeTimeStart": "…", "chargeDuration": 0,
  "preconditioningTemperature": 0.0,
  "preconditioningHeatedStrgWheel": false, "preconditioningHeatedLeftSeat": false, "preconditioningHeatedRightSeat": false,
  "programs": [{
    "programActivationStatus": true, "programType": "…", "programDepartureTime": "…",
    "programActivationMonday": true, "programActivationTuesday": true, "programActivationWednesday": true,
    "programActivationThursday": true, "programActivationFriday": true, "programActivationSaturday": true,
    "programActivationSunday": true, "isDefaultProgram": false
  }]
}
```

Update with `POST CAR/v1/cars/{vin}/actions/ev/settings`. The body is the same flat object, with no `data` wrapper. (APK)

## Trip history

### `GET CAR/v1/cars/{vin}/trip-history?start=YYYY-MM-DD&end=YYYY-MM-DD&type=TYPE`

`type` is `0` for daily entries and `1` for monthly entries. The response has `summaries` under `attributes`; each summary has
`tripsNumber`, `distance` (km), `duration` (minutes), `consumedElectricity` and `savedElectricity` (kWh), and `firstTripStart`. (Client)

`403` "Access is denied for this resource" on the Micra, for every combination of version (`v1`, `v2`) and `type` (`0`, `1`,
`day`, `month`). The same path on bff-web answers `404`: the route doesn't exist there. (Live) The official app shows driving
history only for cars with the matching services, such as `235`. (APK, Inferred)

## Commands

Every command is a `POST` with `Content-Type: application/vnd.api+json` and a JSON:API body. The response is an action resource:
`data.id` is the action ID. (APK, Live)

| Command | Path on `CAR` | Body `data` | Source |
|---|---|---|---|
| Refresh battery | `v1/cars/{vin}/actions/refresh-battery-status` | `{"type":"RefreshBatteryStatus"}` | APK |
| Refresh location | `v1/cars/{vin}/actions/refresh-location` | `{"type":"RefreshLocation"}` | APK, Live (`200` with an action ID) |
| Refresh climate | `v1/cars/{vin}/actions/refresh-hvac-status` | `{"type":"RefreshHvacStatus"}` | APK |
| Wake up | `v1/cars/{vin}/actions/wake-up-vehicle` | `{"type":"WakeUpVehicle"}` | APK |
| Climate start | `v1/cars/{vin}/actions/hvac-start` | `{"type":"HvacStart","attributes":{"action":"start","targetTemperature":21}}` | APK, Live |
| Climate stop | `v1/cars/{vin}/actions/hvac-start` | `{"type":"HvacStart","attributes":{"action":"stop"}}` | APK, Live |
| Climate cancel | `v1/cars/{vin}/actions/hvac-start` | `{"type":"HvacStart","attributes":{"action":"cancel"}}` | APK |
| Charge start | `v1/cars/{vin}/actions/charging-start` | `{"type":"ChargingStart","attributes":{"action":"start"}}` | APK |
| Charge stop | `v1/cars/{vin}/actions/charging-start` | `{"type":"ChargingStart","attributes":{"action":"stop"}}` | APK |
| Horn and lights | `v1/cars/{vin}/actions/horn-lights` | `{"type":"HornLights","attributes":{"action":"start","duration":5,"target":"horn_lights"}}` | Client |
| Lock or unlock | `v1/cars/{vin}/actions/lock-unlock` | `{"type":"LockUnlock","attributes":{"lock":"lock","doorType":"doors_hatch","srp":"…"}}` | Client. Needs the SRP steps that follow. |
| Engine start | `v1/cars/{vin}/actions/engine-start` | `{"type":"EngineStart",…}` | Client |

Notes:

- **Climate:** start with 21 °C and then stop ran on the Micra: `hvac-status` went to `on`, and back to `off` after the stop. (Live)
  `startDateTime` is optional and schedules a start. The app limits the temperature to 16 to 30 °C, with a minimum of 18 on the ZE2
  Leaf and a maximum of 26 on the ZE1 Leaf. (APK)
- **Climate on the ZE2 Leaf:** the app's screen for that car sends more attributes: the seat, steering wheel, and defrost fields of
  `hvac-status`, `hvacFunctionRequest` (`1` for start or adjust, `0` for stop), `srp` (empty string), and the action `adjust`. (APK)
- **Charge stop:** the app's service layer doesn't distinguish stop from start. Whether a car accepts it depends on its services
  (`303`). Not sent to a car for these notes. (APK)
- **Horn and lights:** `action` is `start` or `stop`, and `target` is `horn`, `lights`, or `horn_lights`. (Client)
- **Lock or unlock:** `lock` is `lock` or `unlock`, and `doorType` is `driver_s_door` or `doors_hatch`. (Client)
- **Lock, unlock, and engine start** need a PIN proof: `POST …/actions/srp-initiates` (type `SrpInitiates`) and
  `POST …/actions/srp-sets` (type `SrpSets`) run a Secure Remote Password exchange first. Not traced here. (Client)

## Action status

```
GET POLL/v1/cars/{vin}/actions/status?actionId=ACTION_ID
```

| Status | Meaning | Source |
|---|---|---|
| `PRISTINE`, `PENDING`, `CREATED` | In progress | APK |
| `COMPLETED` | Success | APK, Client |
| `SYNCHRONIZED` | Success for schedules, and for charge start on some cars | APK |
| `CANCELLED` | Failure | Client |
| `TIMEOUT` | Time-out | APK |

- Other attributes: `errorCode`, `error`, `pushStatus`, `timestamp`, `actionType`, `data`, `info`. (APK)
- The app polls every 3 seconds, and also receives the result by silent push. (APK)
- Another client polls `CAR/v1/cars/{vin}/actions/status` instead, every 15 seconds, up to 8 times. (Client)
- Not called live for these notes. Compare status strings without regard to case.
