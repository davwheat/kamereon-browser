# Nissan vehicles

The endpoints that answer, and the fields that they return, depend on the car's platform generation and active services.

Statements in this page are [verified](./README.md#verified-and-unverified-statements) unless marked otherwise.

## Identify a car

Use the following fields of the [vehicle list](./nissan-endpoints.md#vehicle-list):

| Field | Use |
|---|---|
| `modelCode` | The model |
| `canGeneration` | The platform generation. Pass it as `canGen` to the battery endpoint. |
| `ccsGen`, `crossBadged` | The platform family. `crossBadged` appears to mark a Renault-built car (unverified). |
| `iceEvFlag` | `EV` for an electric car |
| `services` | The car's services and their activation states |

Don't use `modelName` to choose behaviour: two generations of Leaf both report `Leaf`.

### Model codes

| `modelCode` | Car | Verified |
|---|---|---|
| `HTB` | Micra EV | Yes |
| `ZE1`, `ZE1-P` | Leaf, second generation | `ZE1-P` only |
| `ZE2`, `ZE2-1` | Leaf, third generation | `ZE2-1` only |
| `FE0`, `FE0-24` | Ariya | No |

Match on the prefix, because a code can have a suffix.

## Differences between models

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

These results can vary with a car's active services.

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

For the range, use `batteryAutonomy` when it's more than `0`, then `rangeHvacOff`, and then `rangeHvacOn`.

### Climate and mileage fields

All three models return `hvacStatus`, `lastUpdateTime`, and `totalMileage`. `HTB` and `ZE2-1` also return
`internalTemperature`. `ZE2-1` also returns `targetTemperature` and the defrost, seat, and steering wheel fields.

## Service IDs

A service is active when its `activationState`, or `state` in some responses, is `ACTIVATED`.

The numbering differs between models. `HTB` and `ZE1-P` use the IDs in the following table. `ZE2-1` mostly uses the 800 and 900
ranges, so a check for a classic ID finds nothing on that model. Treat services as a hint, and decide from the endpoint answers.

The following names are unverified:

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

On `ZE2-1`, `895` covers the charge schedule, `896` covers the climate schedule, and `907` covers climate (unverified).

## Choose an endpoint

1. Call `BFF/v3/cars/{vin}/battery-status` with `canGen` first.
2. If that call fails, fall back to `CAR/v1/cars/{vin}/battery-status`. Its fields have different names. See
   [Battery](./nissan-endpoints.md#battery).
3. Treat `403` on an optional endpoint as "this car doesn't support it", and `404` as "no data yet".
