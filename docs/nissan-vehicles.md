# Nissan vehicles

Which endpoint answers, and with which fields, depends on the car's generation and on its activated services, not on its name.
Marks such as **Live** and **APK** are explained in the [overview](./README.md#how-reliable-each-statement-is).

## Identify a car

Use these fields of the [vehicle list](./nissan-endpoints.md#vehicle-list):

| Field | Use |
|---|---|
| `modelCode` | The model. Stable, unlike `modelName`. |
| `canGeneration` | The generation. Pass it as `canGen` to the battery endpoint. |
| `ccsGen` and `crossBadged` | The platform family, as the app defines it. |
| `iceEvFlag` | `EV` for an electric car. Other values weren't seen. |
| `services` | The features that the car has. |

**Don't route on `modelName`.** A first-generation-platform Leaf (`ZE1`) and the new Leaf (`ZE2`) both report `Leaf`, and the
Micra reports `MICRA` in upper case. (Live, Reported)

### Model codes

| `modelCode` | Car | APK constant | Source |
|---|---|---|---|
| `HTB` | Micra EV (2025) | `MODEL_B1322` | Live |
| `ZE1`, `ZE1-P` | Leaf, second generation | B12P | APK. `ZE1-P` reported. |
| `ZE2` | Leaf, third generation | `MODEL_PZ1D` | APK. `ZE2-1` reported, so match on the prefix. |
| `FE0`, `FE0-24` | Ariya (inferred) | PZ1A | APK |
| `FDD` | Unknown | `MODEL_XDD` | APK. Tied to the `ev/settings` schedule feature. |

Other constants in the app, with no known car: `P33A`, `P33B`, `P33BMY22`, `P33A_GSR2`, `PZ1A_2ND_EVENT`, `P1324`, `R1324`. (APK)

The word "Micra" doesn't appear anywhere in the APK. (APK)

### Platform predicates in the app

| Name in the app | Condition | Source |
|---|---|---|
| EV | `iceEvFlag == "EV"` | APK |
| CCS2 | `ccsGen == "1"` | APK |
| CCS2 XFK | `ccsGen == "1"` and `crossBadged` | APK. The Micra. (Live) |
| `S1()` | (`ccsGen == "0"` or `ccsGen == "2"`) and `crossBadged` | APK |
| CAN generation | `canGeneration` equals `GEN3`, `GEN5`, `C1A`, `C1AH2`, `C1A_HS`, or `C1A_HS EVO`, without regard to case | APK |

`crossBadged` marks a Renault-built Nissan. (Inferred) The ZE2 Leaf has `ccsGen` `1` and isn't cross-badged. (Reported)

## Three real cars

| | Micra EV (Live) | Leaf ZE1 (Reported) | Leaf ZE2 (Reported) |
|---|---|---|---|
| `modelName` | `MICRA` | `Leaf` | `Leaf` |
| `modelCode` | `HTB` | `ZE1-P` | `ZE2-1` |
| `canGeneration` | `C1A_HS EVO` | `GEN3` | `C1A_HS EVO` |
| `ccsGen` | `1` | `0` | `1` |
| `crossBadged` | `true` | `false` | `false` |
| `BFF/v3` battery | `200` | `200` | `200` |
| `CAR/v1` battery | `500` | Not checked; other clients use it | Not checked |
| `CAR/v2` cockpit | `200` | `200` | `200` |
| Location | `404` until the car reports, then `200` | `403` | `200` |
| Climate status | `200` | `200` | `200` |
| Charge limit | `403` | `403` | `200` |
| Charges | `404` "No charge history" (never charged) | `200`, empty | `200`, 42 charges |
| Trip history | `403` | Not checked | Not checked |

### Battery fields by car

| Field | Micra | Leaf ZE1 | Leaf ZE2 |
|---|---|---|---|
| `lastUpdateTime` | Yes, with milliseconds | Yes, with seconds | Yes, with seconds |
| `batteryLevel` | Yes | Yes | Yes |
| `batteryAutonomy` | Yes | `0` | Yes |
| `rangeHvacOn`, `rangeHvacOff` | No | Yes | No |
| `batteryTemperature` | Yes | Yes | Yes |
| `plugStatus` | Only when plugged in | Yes | Yes |
| `chargingStatus` | Yes | Yes | Yes |
| `chargingRemainingTime` | Only when plugged in | Yes | Yes |
| `chargePower` | No | Yes | No |
| `batteryCapacity` | No | Yes | Yes |
| `batteryAvailableEnergy` | No | No | Yes |
| `batteryBarLevel` | No | Yes | No |

Range to display: `batteryAutonomy` when it's above `0`, otherwise `rangeHvacOff`, otherwise `rangeHvacOn`.

### Other fields by car

| Endpoint | Micra | Leaf ZE1 | Leaf ZE2 |
|---|---|---|---|
| Cockpit | `totalMileage`, `fuelQuantity` | `totalMileage` | `totalMileage`, `fuelAutonomy`, `fuelQuantity`, `dueMileage`, `engineOilDrainingRange`, `oilLevel` |
| Climate status | `hvacStatus`, `internalTemperature`, `lastUpdateTime` | `hvacStatus`, `lastUpdateTime` | `hvacStatus`, `targetTemperature`, `internalTemperature`, `hvacDisplayClimateMode`, defrost, seat, and steering wheel fields, `lastUpdateTime` |
| Location | `gpsLatitude`, `gpsLongitude`, `lastUpdateTime` | None | `gpsLatitude`, `gpsLongitude`, `gpsDirection`, `lastUpdateTime` |

## Service IDs

A service counts when its `activationState` (or `state`) is `ACTIVATED`.

### Activated services seen

| Car | Services |
|---|---|
| Micra EV | `12`, `97`, `107`, `202`, `299`, `308`, `317`, `319`, `344`, `366` |
| Leaf ZE1 | `15`, `18`, `29`, `34`, `74`, `80`, `107`, `202`, `208`, `213`, `232`, `233`, `235`, `249`, `262`, `299`, `312`, `317`, `319`, `320`, `322`, `340`, `341`, `342`, `344`, `345`, `347`, `358`, `359`, `360`, `2121`, `2122` |
| Leaf ZE2 | `1`, `420`, `730`, `740`, `810`, `827`, `835`, `836`, `851`, `860`, `861`, `863`, `864`, `866`, `874` to `880`, `883` to `886`, `888`, `889`, `891`, `893` to `899`, `901`, `903` to `907`, `909`, `913`, `915`, `916`, `919`, `5001`, `5125` |

The ZE2 Leaf uses a different numbering (the 800 and 900 range). **A feature check written for the Micra or the ZE1 Leaf finds
nothing on a ZE2 Leaf.** The app knows some of these: `895` (remote charge synchronisation and the charge schedule), `896`
(climate scheduling), `907` and `922` (climate). (APK) The rest aren't mapped.

### Names

From another client's source (Client). The names describe the classic numbering only.

| ID | Name | ID | Name |
|---|---|---|---|
| `1` | Breakdown assistance call | `235` | Driving journey history |
| `4` | eCall | `299` | Charging start |
| `9` | Stolen vehicle tracking | `303` | Charging stop |
| `12` | My car finder | `307` | Interior temperature settings |
| `15` | MIL on notification | `311` | Climate on/off notification |
| `18` | Vehicle health report | `314` | Plug-in reminder |
| `27` | App door locking | `317` | Charging stop notification |
| `96` | Remote engine start | `319` | Battery status |
| `97` | Horn and lights | `320` | Battery heating notification |
| `101` | Maintenance alert | `322` | Vehicle state of charge percent |
| `107` | Vehicle software updates | `323` | Battery state of health percent |
| `202` | Vehicle status check | `340` | Driving analysis |
| `2021` | Lock status check | `344` | Charging consumption history |
| `2042` | Temperature | `345` | Battery monitoring |
| `2121`, `2122` | Vehicle data | `347` | Battery data |
| `232` | Dynamic EV range | `360` | EV range |
| `233` | Eco route calculation | `366` | Climate on/off |

### What the app requires

For a CCS2 XFK car such as the Micra (APK):

| Feature | Service |
|---|---|
| Battery | `319` |
| Climate | `366` |
| Charging history | `344` |
| Odometer | `202` |
| Horn and lights | `97` |
| Climate scheduling | `308` |

For other cars (APK):

| Feature | Services |
|---|---|
| Battery, EV with `S1()` | (`299` and `362`) or `319` |
| Battery, other cars | `299`, `319`, and `322` |
| Climate, EV with `S1()` | `366` |

Consequences seen on the Micra (Live):

- **No charge stop:** `299` is activated and `303` isn't. Offer charge start only, or neither.
- **No trip history:** `235` isn't activated, and `trip-history` answers `403`.
- **No charge limit:** `minimum-charge-limit` answers `403`. To estimate a charging power, ask the owner for the limit.

## Recommended routing

1. Read `canGeneration` and call `BFF/v3/cars/{vin}/battery-status?canGen=…` first. It answered for every car seen.
2. Fall back to `CAR/v1/cars/{vin}/battery-status` only if `v3` fails. On that path, the fields are `rangeHvacOff`,
   `rangeHvacOn`, `chargeStatus`, `chargePower`, `timeRequiredToFullSlow`, `timeRequiredToFullNormal`, and
   `timeRequiredToFullFast`. (Client)
3. Treat `403` and `404` on an optional endpoint as "this car doesn't have it", and remember the answer per VIN, so the app
   doesn't ask again on every refresh.
4. Decide which controls to show from the endpoint answers, and use `services` only as a hint: the numbering differs between
   generations.
