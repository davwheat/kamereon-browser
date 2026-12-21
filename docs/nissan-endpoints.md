# Nissan endpoints

Every request uses the headers in [Nissan sign-in](./nissan-auth.md#headers-on-data-calls).

In tables with a **Verified** column, the column applies to that row. Other statements in this page are
[verified](./README.md#verified-and-unverified-statements) unless marked otherwise.

The paths use the following abbreviations:

| Abbreviation | Base URL |
|---|---|
| `BFF` | `https://nci-bff-web-prod.apps.eu2.kamereon.io/bff-web` |
| `CAR` | `https://alliance-platform-caradapter-prod.apps.eu2.kamereon.io/car-adapter` |
| `USER` | `https://alliance-platform-usersadapter-prod.apps.eu2.kamereon.io/user-adapter` |
| `POLL` | `https://alliance-platform-action-status-polling-prod.apps.eu2.kamereon.io` |

## Response format

- Data responses are JSON:API: `{"data":{"type":"…","id":"VIN","attributes":{…}}}`. The fields in this page are the content of
  `attributes`, unless stated otherwise.
- Errors have the form
  `{"errors":[{"status":"Forbidden","code":"403","title":"security.access","detail":"…"}]}`.
- Any field can be missing, and one car can return different fields at different times.
- `lastUpdateTime` is ISO 8601 in UTC, with or without milliseconds. It might also omit the seconds (unverified).

## Summary

| Data | Request | Verified |
|---|---|---|
| User ID | `GET USER/v1/users/current` | Yes |
| Vehicles | `GET BFF/v1/users/{userId}/vehicle` | Yes |
| Vehicles, alternative | `GET BFF/v5/users/{userId}/cars` | Yes |
| Battery | `GET BFF/v3/cars/{vin}/battery-status?canGen=CAN_GENERATION` | Yes |
| Battery, older cars | `GET CAR/v1/cars/{vin}/battery-status` | No. Answers `500` on `HTB`. |
| Mileage | `GET CAR/v2/cars/{vin}/cockpit` | Yes |
| Location | `GET CAR/v1/cars/{vin}/location` | Yes |
| Climate status | `GET CAR/v1/cars/{vin}/hvac-status` | Yes |
| Charge history | `GET BFF/v1/cars/{vin}/charges?start=YYYYMMDD&end=YYYYMMDD` | Yes |
| Charge history, alternative | `GET CAR/v1/cars/{vin}/charges?start=YYYY-MM-DD&end=YYYY-MM-DD` | Yes |
| Charge summaries | `GET BFF/v1/cars/{vin}/charge-history?type=month&start=YYYYMM&end=YYYYMM` | No |
| Charge limit | `GET BFF/v1/cars/{vin}/minimum-charge-limit` | Yes |
| Charge schedule | `GET CAR/v1/cars/{vin}/charging-settings` | No |
| EV settings | `GET CAR/v1/cars/{vin}/ev/settings` | No |
| Trip history | `GET CAR/v1/cars/{vin}/trip-history?start=YYYY-MM-DD&end=YYYY-MM-DD&type=TYPE` | No. Answers `403` on `HTB`. |
| Lock status | `GET CAR/v1/cars/{vin}/lock-status` | No |
| Action status | `GET POLL/v1/cars/{vin}/actions/status?actionId=ACTION_ID` | No |
| Action status, alternative | `GET CAR/v1/cars/{vin}/actions/status?actionId=ACTION_ID` | No |

## Vehicle list

`GET BFF/v1/users/{userId}/vehicle`

`data` is an array of vehicles, not a JSON:API resource. The following example shows the most useful fields:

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

`nickname`, `modelYear`, `registrationNumber`, `color`, and `pictureURL` are unverified. For the meaning of the platform fields
and service IDs, see [Nissan vehicles](./nissan-vehicles.md).

## Battery

`GET BFF/v3/cars/{vin}/battery-status?canGen=CAN_GENERATION`

Replace `CAN_GENERATION` with the car's `canGeneration`, URL-encoded. `C1A_HS EVO` contains a space.

| Field | Meaning |
|---|---|
| `lastUpdateTime` | The time of the reading |
| `batteryLevel` | State of charge, % |
| `batteryAutonomy` | Range, km |
| `rangeHvacOff`, `rangeHvacOn` | Range without and with climate control, km |
| `batteryTemperature` | °C |
| `plugStatus` | `0` unplugged, `1` plugged in, `-1` error |
| `chargingStatus` | A decimal number. See the following table. |
| `chargingRemainingTime` | Minutes to the end of the charge |
| `chargePower` | A level, not kW: `1` slow, `2` standard, `3` fast (meanings unverified) |
| `batteryCapacity`, `batteryAvailableEnergy` | Probably kWh (units unverified) |
| `batteryBarLevel` | Bars on the dashboard gauge |

For the fields that each model returns, see [Battery fields](./nissan-vehicles.md#battery-fields).

| `chargingStatus` | Meaning | Verified |
|---|---|---|
| `0` | Not charging | Yes |
| `0.1` | Waiting for a scheduled charge | No |
| `0.2` | Charge ended | No |
| `0.3` | Plugged in, but not drawing power | Yes |
| `0.4` | Charging flap open | No |
| `1` | Charging | Yes |
| `-1` | Error | No |
| `-1.1` | Unavailable | No |

When `plugStatus` is missing, treat a `chargingStatus` of more than `0` as plugged in.

### Older battery endpoint

`CAR/v1/cars/{vin}/battery-status` uses different names: `chargeStatus` instead of `chargingStatus`, and
`timeRequiredToFullSlow`, `timeRequiredToFullNormal`, and `timeRequiredToFullFast` instead of `chargingRemainingTime`
(unverified).

### Charging power

No endpoint returns the charging power in kW. To estimate it, use the following formula:

```
power_kW = capacity_kWh × (limit_% − level_%) / 100 / (remaining_minutes / 60)
```

The estimate depends on the charge limit. If the car doesn't report its limit, ask the owner for it: assuming 100% for a car
that stops at 80% makes the result too high.

## Mileage

`GET CAR/v2/cars/{vin}/cockpit`

`totalMileage` is the odometer reading in km. Some cars also return fuel, oil, and service fields, which don't apply to an EV.

## Location

`GET CAR/v1/cars/{vin}/location`

```json
{ "gpsLatitude": 0.0, "gpsLongitude": 0.0, "gpsDirection": 0.0, "lastUpdateTime": "…" }
```

- `404` with the detail "There is no data for this vin" means that the car hasn't sent a position.
- `403` means that the car has no car finder service.
- A position can take much longer than a few minutes to arrive after a refresh command.

## Climate status

`GET CAR/v1/cars/{vin}/hvac-status`

| Field | Meaning |
|---|---|
| `hvacStatus` | `on`, `off`, or `unknown` |
| `internalTemperature`, `targetTemperature` | °C |
| `lastUpdateTime` | The time of the reading |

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

- A wide range, such as `20000101` to `20401231`, returns the full history.
- `404` with the detail "No charge history" means that the list is empty.
- `chargeDuration` appears to be in minutes, and `chargeEnergyRecovered` in kWh (unverified).

`GET BFF/v1/cars/{vin}/charge-history` returns totals per `month` or `day` in `chargeSummaries` (unverified).

## Charge limit

`GET BFF/v1/cars/{vin}/minimum-charge-limit`

```json
{ "stopChargingTarget": 80, "notificationTarget": 20 }
```

`stopChargingTarget` appears to be the state of charge at which charging stops (unverified).

To set the limit, send the following body to `POST BFF/v1/cars/{vin}/actions/minimum-charge` (unverified). `target` is a string:

```json
{"data":{"type":"MinimumCharge","attributes":{"target":"80"}}}
```

## Schedules

Everything in this section is unverified, and the app doesn't use it.

`GET CAR/v1/cars/{vin}/charging-settings` returns a `mode` and a list of `schedules`. Each schedule has an `id`, an `activated`
flag, and a `startTime` and `duration` for each weekday. To update the schedules, send `POST CAR/v2/cars/{vin}/actions/charge-schedule`
with the type `ChargeSchedule`.

`GET CAR/v1/cars/{vin}/ev/settings` returns charge and climate programs as a flat object. To update them, send the same object,
without a `data` wrapper, to `POST CAR/v1/cars/{vin}/actions/ev/settings`.

## Trip history

`GET CAR/v1/cars/{vin}/trip-history?start=YYYY-MM-DD&end=YYYY-MM-DD&type=TYPE`

`type` is `0` for daily and `1` for monthly entries. Each entry in `summaries` has `tripsNumber`, `distance` (km), `duration`
(minutes), `consumedElectricity` and `savedElectricity` (kWh), and `firstTripStart` (unverified).

A car without the matching service, such as `235`, answers `403`.

## Commands

A command is a `POST` request with `Content-Type: application/vnd.api+json` and a JSON:API body. The `data.id` field of the
response is the action ID. An accepted command isn't a completed one: check the [action status](#action-status), or read the
car's state again.

| Command | Path on `CAR/v1/cars/{vin}/actions` | `data` in the body | Verified |
|---|---|---|---|
| Refresh battery | `refresh-battery-status` | `{"type":"RefreshBatteryStatus"}` | No |
| Refresh location | `refresh-location` | `{"type":"RefreshLocation"}` | Yes |
| Refresh climate | `refresh-hvac-status` | `{"type":"RefreshHvacStatus"}` | No |
| Start climate | `hvac-start` | `{"type":"HvacStart","attributes":{"action":"start","targetTemperature":21}}` | Yes |
| Stop climate | `hvac-start` | `{"type":"HvacStart","attributes":{"action":"stop"}}` | Yes |
| Start charge | `charging-start` | `{"type":"ChargingStart","attributes":{"action":"start"}}` | No |
| Stop charge | `charging-start` | `{"type":"ChargingStart","attributes":{"action":"stop"}}` | No |
| Horn and lights | `horn-lights` | `{"type":"HornLights","attributes":{"action":"start","duration":5,"target":"horn_lights"}}` | No |

The following notes are unverified:

- **Climate:** the official app allows 16 to 30 °C, with a minimum of 18 °C on `ZE2` and a maximum of 26 °C on `ZE1`. To
  schedule a start, add `startDateTime`. On `ZE2`, the official app also sends seat, steering wheel, and defrost attributes.
- **Stop charge:** a car might need service `303`.
- **Horn and lights:** `target` is `horn`, `lights`, or `horn_lights`.
- **Lock, unlock, and engine start:** these commands need a Secure Remote Password exchange, which the app doesn't implement.

## Action status

`GET POLL/v1/cars/{vin}/actions/status?actionId=ACTION_ID`

The status values are unverified. Compare them without regard to case.

| Status | Meaning |
|---|---|
| `PRISTINE`, `PENDING`, `CREATED` | In progress |
| `COMPLETED` | Success |
| `SYNCHRONIZED` | Success for schedules, and for charge start on some cars |
| `CANCELLED` | Failure |
| `TIMEOUT` | The car didn't answer in time |

The app tries `CAR` when the `POLL` host doesn't answer. If neither answers, it reads the car's state again.
