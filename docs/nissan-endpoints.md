# Nissan endpoints

All requests use the headers from [Nissan sign-in](./nissan-auth.md#headers-on-data-calls).

Unless a table has its own **Verified** column, everything here is [verified](./README.md#verified-and-unverified) unless
marked otherwise.

Base URL shorthand:

| Prefix | Base URL |
|---|---|
| `BFF` | `https://nci-bff-web-prod.apps.eu2.kamereon.io/bff-web` |
| `CAR` | `https://alliance-platform-caradapter-prod.apps.eu2.kamereon.io/car-adapter` |
| `USER` | `https://alliance-platform-usersadapter-prod.apps.eu2.kamereon.io/user-adapter` |
| `POLL` | `https://alliance-platform-action-status-polling-prod.apps.eu2.kamereon.io` |

## Response format

- Data responses are JSON:API: `{"data":{"type":"…","id":"VIN","attributes":{…}}}`. Field lists below refer to
  `attributes` unless noted.
- Errors look like `{"errors":[{"status":"Forbidden","code":"403","title":"security.access","detail":"…"}]}`.
- Any field may be absent, and responses can vary between calls for the same car.
- `lastUpdateTime` is UTC ISO 8601, with or without milliseconds (possibly without seconds — unverified).

## Summary

| Data | Request | Verified |
|---|---|---|
| User ID | `GET USER/v1/users/current` | Yes |
| Vehicles | `GET BFF/v1/users/{userId}/vehicle` | Yes |
| Vehicles, alt | `GET BFF/v5/users/{userId}/cars` | Yes |
| Battery | `GET BFF/v3/cars/{vin}/battery-status?canGen=CAN_GENERATION` | Yes |
| Battery, older cars | `GET CAR/v1/cars/{vin}/battery-status` | No (`500` on `HTB`) |
| Mileage | `GET CAR/v2/cars/{vin}/cockpit` | Yes |
| Location | `GET CAR/v1/cars/{vin}/location` | Yes |
| Climate status | `GET CAR/v1/cars/{vin}/hvac-status` | Yes |
| Charge history | `GET BFF/v1/cars/{vin}/charges?start=YYYYMMDD&end=YYYYMMDD` | Yes |
| Charge history, alt | `GET CAR/v1/cars/{vin}/charges?start=YYYY-MM-DD&end=YYYY-MM-DD` | Yes |
| Charge summaries | `GET BFF/v1/cars/{vin}/charge-history?type=month&start=YYYYMM&end=YYYYMM` | No |
| Charge limit | `GET BFF/v1/cars/{vin}/minimum-charge-limit` | Yes |
| Charge schedule | `GET CAR/v1/cars/{vin}/charging-settings` | No |
| EV settings | `GET CAR/v1/cars/{vin}/ev/settings` | No |
| Trip history | `GET CAR/v1/cars/{vin}/trip-history?start=YYYY-MM-DD&end=YYYY-MM-DD&type=TYPE` | No (`403` on `HTB`) |
| Lock status | `GET CAR/v1/cars/{vin}/lock-status` | No |
| Action status | `GET POLL/v1/cars/{vin}/actions/status?actionId=ACTION_ID` | No |
| Action status, alt | `GET CAR/v1/cars/{vin}/actions/status?actionId=ACTION_ID` | No |

## Vehicle list

`GET BFF/v1/users/{userId}/vehicle`

`data` is an array of vehicles rather than a JSON:API resource:

```json
{
  "data": [{
    "vin": "…",
    "modelCode": "HTB", "modelName": "MICRA", "modelYear": "…",
    "nickname": "…", "registrationNumber": "…", "color": "…", "pictureURL": "…",
    "iceEvFlag": "EV",
    "canGeneration": "C1A_HS EVO",
    "ccsGen": "1",
    "crossBadged": true,
    "services": [{ "id": 319, "activationState": "ACTIVATED" }]
  }]
}
```

`nickname`, `modelYear`, `registrationNumber`, `color`, and `pictureURL` are unverified. See
[Nissan vehicles](./nissan-vehicles.md) for platform fields and service IDs.

## Battery

`GET BFF/v3/cars/{vin}/battery-status?canGen=CAN_GENERATION`

URL-encode `CAN_GENERATION` (`C1A_HS EVO` has a space).

| Field | Meaning |
|---|---|
| `lastUpdateTime` | Reading timestamp |
| `batteryLevel` | State of charge (%) |
| `batteryAutonomy` | Range (km) |
| `rangeHvacOff`, `rangeHvacOn` | Range with climate off / on (km) |
| `batteryTemperature` | °C |
| `plugStatus` | `0` unplugged, `1` plugged in, `-1` error |
| `chargingStatus` | Decimal status (table below) |
| `chargingRemainingTime` | Minutes remaining |
| `chargePower` | Level, not kW: `1` slow, `2` standard, `3` fast (unverified) |
| `batteryCapacity`, `batteryAvailableEnergy` | Likely kWh (units unverified) |
| `batteryBarLevel` | Dashboard gauge bars |

See [Battery fields](./nissan-vehicles.md#battery-fields) for which models return which fields.

| `chargingStatus` | Meaning | Verified |
|---|---|---|
| `0` | Not charging | Yes |
| `0.1` | Waiting for schedule | No |
| `0.2` | Charge ended | No |
| `0.3` | Plugged in, waiting for power | Yes |
| `0.4` | Charging flap open | No |
| `1` | Charging | Yes |
| `-1` | Error | No |
| `-1.1` | Unavailable | No |

If `plugStatus` is omitted, treat `chargingStatus > 0` as plugged in.

### Older battery endpoint

`CAR/v1/cars/{vin}/battery-status` renames `chargingStatus` to `chargeStatus` and replaces `chargingRemainingTime` with
`timeRequiredToFullSlow`, `timeRequiredToFullNormal`, and `timeRequiredToFullFast` (unverified).

### Charging power

No endpoint reports power in kW. Estimate it as:

```
power_kW = capacity_kWh × (limit_% − level_%) / 100 / (remaining_minutes / 60)
```

If the car doesn't report its charge limit, ask the user — assuming 100% when a car stops at 80% overestimates power.

## Mileage

`GET CAR/v2/cars/{vin}/cockpit`

`totalMileage` is the odometer in km. Some cars also include unused fuel, oil, and service fields.

## Location

`GET CAR/v1/cars/{vin}/location`

```json
{ "gpsLatitude": 0.0, "gpsLongitude": 0.0, "gpsDirection": 0.0, "lastUpdateTime": "…" }
```

- `404` ("There is no data for this vin") means the car hasn't reported a location yet.
- `403` means car finder isn't enabled.
- Fresh locations after a refresh command can take well over a few minutes to arrive.

## Climate status

`GET CAR/v1/cars/{vin}/hvac-status`

| Field | Meaning |
|---|---|
| `hvacStatus` | `on`, `off`, or `unknown` |
| `internalTemperature`, `targetTemperature` | °C |
| `lastUpdateTime` | Reading timestamp |

Some models also return defrost, seat, and steering wheel fields.

## Charge history

`GET BFF/v1/cars/{vin}/charges?start=YYYYMMDD&end=YYYYMMDD`

```json
{ "charges": [{
  "chargeStartDate": "…", "chargeEndDate": "…",
  "chargeDuration": 0,
  "chargeStartBatteryLevel": 0, "chargeEndBatteryLevel": 0,
  "chargeEnergyRecovered": 0.0
}] }
```

- A wide range like `20000101`–`20401231` returns the full history.
- `404` ("No charge history") means the list is empty.
- `chargeDuration` appears to be minutes and `chargeEnergyRecovered` kWh (unverified).

`GET BFF/v1/cars/{vin}/charge-history` returns `month` or `day` totals in `chargeSummaries` (unverified).

## Charge limit

`GET BFF/v1/cars/{vin}/minimum-charge-limit`

```json
{ "stopChargingTarget": 80, "notificationTarget": 20 }
```

`stopChargingTarget` appears to be the stop SoC percentage (unverified).

Set it with `POST BFF/v1/cars/{vin}/actions/minimum-charge` (unverified; `target` is a string):

```json
{"data":{"type":"MinimumCharge","attributes":{"target":"80"}}}
```

## Schedules

Unverified and unused by the app.

- `GET CAR/v1/cars/{vin}/charging-settings` returns `mode` and `schedules` (`id`, `activated`, weekday `startTime` and
  `duration`). Update via `POST CAR/v2/cars/{vin}/actions/charge-schedule` (type `ChargeSchedule`).
- `GET CAR/v1/cars/{vin}/ev/settings` returns charge and climate programs as a flat object. Update by posting the same
  flat object (no `data` wrapper) to `POST CAR/v1/cars/{vin}/actions/ev/settings`.

## Trip history

`GET CAR/v1/cars/{vin}/trip-history?start=YYYY-MM-DD&end=YYYY-MM-DD&type=TYPE`

`type`: `0` for daily, `1` for monthly. Each entry in `summaries` has `tripsNumber`, `distance` (km), `duration` (min),
`consumedElectricity` / `savedElectricity` (kWh), and `firstTripStart` (unverified).

Cars without the matching service (e.g. `235`) return `403`.

## Commands

Commands are `POST` requests with `Content-Type: application/vnd.api+json` and a JSON:API body. `data.id` in the response
is the action ID. Accepting a command doesn't mean it succeeded — check [action status](#action-status) or re-read state.

| Command | Path under `CAR/v1/cars/{vin}/actions` | `data` payload | Verified |
|---|---|---|---|
| Refresh battery | `refresh-battery-status` | `{"type":"RefreshBatteryStatus"}` | No |
| Refresh location | `refresh-location` | `{"type":"RefreshLocation"}` | Yes |
| Refresh climate | `refresh-hvac-status` | `{"type":"RefreshHvacStatus"}` | No |
| Start climate | `hvac-start` | `{"type":"HvacStart","attributes":{"action":"start","targetTemperature":21}}` | Yes |
| Stop climate | `hvac-start` | `{"type":"HvacStart","attributes":{"action":"stop"}}` | Yes |
| Start charge | `charging-start` | `{"type":"ChargingStart","attributes":{"action":"start"}}` | No |
| Stop charge | `charging-start` | `{"type":"ChargingStart","attributes":{"action":"stop"}}` | No |
| Horn and lights | `horn-lights` | `{"type":"HornLights","attributes":{"action":"start","duration":5,"target":"horn_lights"}}` | No |

Unverified notes:

- **Climate:** 16–30 °C overall, 18 °C min on `ZE2`, 26 °C max on `ZE1`. Add `startDateTime` to schedule. `ZE2` also
  supports seat, steering wheel, and defrost attributes.
- **Stop charge:** may require service `303`.
- **Horn and lights:** `target` is `horn`, `lights`, or `horn_lights`.
- **Lock, unlock, engine start:** require SRP exchange (not implemented).

## Action status

`GET POLL/v1/cars/{vin}/actions/status?actionId=ACTION_ID`

Status values are unverified; compare case-insensitively:

| Status | Meaning |
|---|---|
| `PRISTINE`, `PENDING`, `CREATED` | In progress |
| `COMPLETED` | Success |
| `SYNCHRONIZED` | Success (schedules, and charge start on some cars) |
| `CANCELLED` | Failed |
| `TIMEOUT` | Timed out |

The app falls back to `CAR` if `POLL` doesn't respond, and re-reads vehicle state if neither answers.
