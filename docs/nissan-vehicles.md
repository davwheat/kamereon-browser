# Nissan vehicles

Endpoint support and returned fields depend on platform generation and active services.

Everything here is [verified](./README.md#verified-and-unverified) unless marked otherwise.

## Identifying a car

From the [vehicle list](./nissan-endpoints.md#vehicle-list):

| Field | Use |
|---|---|
| `modelCode` | Model identifier |
| `canGeneration` | Platform generation (passed as `canGen` to the battery endpoint) |
| `ccsGen`, `crossBadged` | Platform family (`crossBadged` appears to mark Renault-built cars — unverified) |
| `iceEvFlag` | `EV` for electric cars |
| `services` | Service IDs and activation states |

Don't branch on `modelName` — both Leaf generations report `Leaf`.

### Model codes

| `modelCode` | Car | Verified |
|---|---|---|
| `HTB` | Micra EV | Yes |
| `ZE1`, `ZE1-P` | Leaf (2nd gen) | `ZE1-P` only |
| `ZE2`, `ZE2-1` | Leaf (3rd gen) | `ZE2-1` only |
| `FE0`, `FE0-24` | Ariya | No |

Match by prefix, as codes can have suffixes.

## Model differences

| | `HTB` | `ZE1-P` | `ZE2-1` |
|---|---|---|---|
| `canGeneration` | `C1A_HS EVO` | `GEN3` | `C1A_HS EVO` |
| `ccsGen` | `1` | `0` | `1` |
| `crossBadged` | `true` | `false` | `false` |
| Battery (`BFF/v3`) | Yes | Yes | Yes |
| Mileage | Yes | Yes | Yes |
| Climate status | Yes | Yes | Yes |
| Location | Yes | `403` | Yes |
| Charge limit | `403` | `403` | Yes |
| Trip history | `403` | Unknown | Unknown |

Results can vary depending on active services.

### Battery fields

| Field | `HTB` | `ZE1-P` | `ZE2-1` |
|---|---|---|---|
| `batteryLevel`, `batteryTemperature`, `chargingStatus` | Yes | Yes | Yes |
| `batteryAutonomy` | Yes | Always `0` | Yes |
| `rangeHvacOn`, `rangeHvacOff` | No | Yes | No |
| `plugStatus`, `chargingRemainingTime` | Only when plugged in | Yes | Yes |
| `chargePower` | No | Yes | No |
| `batteryCapacity` | No | Yes | Yes |
| `batteryAvailableEnergy` | No | No | Yes |
| `batteryBarLevel` | No | Yes | No |

Pick range in order: `batteryAutonomy` (if `> 0`), then `rangeHvacOff`, then `rangeHvacOn`.

### Climate and mileage fields

All three models return `hvacStatus`, `lastUpdateTime`, and `totalMileage`. `HTB` and `ZE2-1` add `internalTemperature`;
`ZE2-1` adds `targetTemperature` plus defrost, seat, and steering wheel fields.

## Service IDs

A service is active when `activationState` (or `state`) is `ACTIVATED`.

`HTB` and `ZE1-P` use the classic IDs below. `ZE2-1` mostly uses the 800–900 range, so checking classic IDs won't match
it. Treat service IDs as hints and trust endpoint responses.

Service names below are unverified:

| ID | Name | ID | Name |
|---|---|---|---|
| `12` | Car finder | `307` | Interior temperature settings |
| `97` | Horn and lights | `308` | Climate schedule |
| `107` | Vehicle software updates | `317` | Charging stop notification |
| `202` | Vehicle status check | `319` | Battery status |
| `232` | Dynamic EV range | `344` | Charging history |
| `235` | Driving history | `360` | EV range |
| `299` | Charging start | `366` | Climate on and off |
| `303` | Charging stop | | |

On `ZE2-1`, `895` is charge schedule, `896` is climate schedule, and `907` is climate (unverified).

## Endpoint selection

1. Call `BFF/v3/cars/{vin}/battery-status` with `canGen`.
2. On failure, fall back to `CAR/v1/cars/{vin}/battery-status` (see [Battery](./nissan-endpoints.md#battery)).
3. Treat `403` on optional endpoints as unsupported and `404` as no data yet.
