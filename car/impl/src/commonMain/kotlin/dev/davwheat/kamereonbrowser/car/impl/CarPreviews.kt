package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.davwheat.kamereonbrowser.data.DistanceUnit
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.ChargingState
import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.ClimateStatus
import dev.davwheat.kamereonbrowser.data.model.Cockpit
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.HornLightsTarget
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.PlugState
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleLocation
import dev.davwheat.kamereonbrowser.data.model.VehicleSnapshot
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val previewNow: Instant = Clock.System.now()

private fun minutesAgo(minutes: Long): Instant = previewNow - minutes.minutes

private val micra = Vehicle(
    vin = "VNVMICRAPREVIEW0042",
    brand = Brand.NISSAN,
    modelCode = "XFK",
    modelName = "MICRA",
    nickname = null,
    modelYear = "2025",
    color = null,
    pictureUrl = null,
    registrationNumber = "AB25 CDE",
    canGeneration = null,
    ccsGen = null,
    crossBadged = true,
    isElectric = true,
    activeServiceIds = emptySet(),
)

private val leaf = micra.copy(
    vin = "SJNFAAZE1PREVIEW1234",
    crossBadged = false,
    modelCode = "ZE1",
    modelName = "LEAF",
    nickname = "Leafy",
    modelYear = "2019",
    registrationNumber = "LF19 XYZ",
)

private val zoe = micra.copy(
    vin = "VF1ZOEPREVIEW000077",
    brand = Brand.RENAULT,
    crossBadged = false,
    modelCode = "X10",
    modelName = "ZOE",
    modelYear = "2021",
    registrationNumber = "ZO21 EVR",
)

private val micraSnapshot = VehicleSnapshot(
    battery = Loadable.Ready(
        BatteryStatus(
            levelPercent = 62,
            rangeKm = 241,
            rangeHvacOnKm = 219,
            temperatureC = 21,
            plug = PlugState.UNKNOWN,
            charging = ChargingState.CHARGING,
            remainingMinutes = 80,
            chargePowerLevel = null,
            capacity = null,
            availableEnergy = null,
            barLevel = null,
            updatedAt = minutesAgo(5),
        ),
        fetchedAt = previewNow,
    ),
    cockpit = Loadable.Ready(Cockpit(totalMileageKm = 12_480.0, fuelAutonomyKm = null, fuelQuantity = null), previewNow),
    location = Loadable.Ready(VehicleLocation(51.50072, -0.12462, 90.0, minutesAgo(42)), previewNow),
    climate = Loadable.Ready(ClimateStatus(ClimateState.ON, 19.0, 21.0, 8.0, minutesAgo(5)), previewNow),
)

private val leafSnapshot = VehicleSnapshot(
    battery = Loadable.Ready(
        BatteryStatus(
            levelPercent = 84,
            rangeKm = 198,
            rangeHvacOnKm = null,
            temperatureC = null,
            plug = PlugState.UNPLUGGED,
            charging = ChargingState.NOT_CHARGING,
            remainingMinutes = null,
            chargePowerLevel = null,
            capacity = null,
            availableEnergy = null,
            barLevel = 10,
            updatedAt = minutesAgo(180),
        ),
        fetchedAt = previewNow,
    ),
    cockpit = Loadable.Ready(Cockpit(totalMileageKm = 48_213.0, fuelAutonomyKm = null, fuelQuantity = null), previewNow),
    location = Loadable.Unsupported(403),
    climate = Loadable.Ready(ClimateStatus(ClimateState.OFF, null, null, null, minutesAgo(180)), previewNow),
)

private val micraCharging = CarUiState(
    vehicles = Loadable.Ready(listOf(micra, leaf), previewNow),
    selectedVin = micra.vin,
    snapshot = micraSnapshot,
    commands = mapOf(CommandKind.HORN_LIGHTS to CommandProgress.WaitingForCar("action-1")),
    hornLightsTarget = HornLightsTarget.LIGHTS,
)

private val leafResting = CarUiState(
    vehicles = Loadable.Ready(listOf(micra, leaf), previewNow),
    selectedVin = leaf.vin,
    snapshot = leafSnapshot,
    commands = mapOf(CommandKind.HORN_LIGHTS to CommandProgress.Unconfirmed),
    hornLightsTarget = HornLightsTarget.HORN,
)

private val firstLoad = CarUiState(
    vehicles = Loadable.Ready(listOf(micra), previewNow),
    selectedVin = micra.vin,
    snapshot = VehicleSnapshot(
        battery = Loadable.Loading,
        cockpit = Loadable.Loading,
        location = Loadable.Loading,
        climate = Loadable.Loading,
    ),
)

private val batteryFailed = micraCharging.copy(
    snapshot = micraSnapshot.copy(
        battery = Loadable.Failed(ApiError("GET /v1/cars/{vin}/battery-status", 502, "Bad gateway")),
        cockpit = Loadable.Failed(ApiError("GET /v1/cars/{vin}/cockpit", 500, "Server error")),
        location = Loadable.Empty(null),
    ),
    commands = mapOf(
        CommandKind.HORN_LIGHTS to CommandProgress.Failed(
            ApiError("POST /v1/cars/{vin}/actions/horn-lights", 409, "Conflict"),
        ),
    ),
)

@Composable
private fun PreviewSurface(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    KamereonTheme(darkTheme = darkTheme, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surface, content = content)
    }
}

@Preview(name = "Charging, light", heightDp = 1500)
@Composable
private fun ChargingPreview() = PreviewSurface { CarScreen(micraCharging, CarActions()) }

@Preview(name = "Charging, dark", heightDp = 1500)
@Composable
private fun ChargingDarkPreview() = PreviewSurface(darkTheme = true) { CarScreen(micraCharging, CarActions()) }

@Preview(name = "Resting, no location, light", heightDp = 1500)
@Composable
private fun RestingPreview() = PreviewSurface { CarScreen(leafResting.copy(accounts = listOf(Brand.DEMO)), CarActions()) }

@Preview(name = "Resting, no location, dark", heightDp = 1500)
@Composable
private fun RestingDarkPreview() = PreviewSurface(darkTheme = true) { CarScreen(leafResting.copy(accounts = listOf(Brand.DEMO)), CarActions()) }

@Preview(name = "First load, light")
@Composable
private fun FirstLoadPreview() = PreviewSurface { CarScreen(firstLoad, CarActions()) }

@Preview(name = "First load, dark")
@Composable
private fun FirstLoadDarkPreview() = PreviewSurface(darkTheme = true) { CarScreen(firstLoad, CarActions()) }

@Preview(name = "Battery failed, light", heightDp = 1500)
@Composable
private fun BatteryFailedPreview() = PreviewSurface { CarScreen(batteryFailed, CarActions()) }

@Preview(name = "Battery failed, dark", heightDp = 1500)
@Composable
private fun BatteryFailedDarkPreview() = PreviewSurface(darkTheme = true) { CarScreen(batteryFailed, CarActions()) }

@Preview(name = "No cars")
@Composable
private fun NoCarsPreview() = PreviewSurface {
    CarScreen(CarUiState(vehicles = Loadable.Ready(emptyList(), previewNow)), CarActions())
}

@Preview(name = "Cars sheet, demo, light")
@Composable
private fun CarsSheetPreview() = PreviewSurface {
    CarsSheetContent(
        cars = listOf(micra, leaf),
        selectedVin = micra.vin,
        accounts = AccountsUi(brands = listOf(Brand.DEMO)),
        distanceUnit = DistanceUnit.MILES,
        onDistanceUnitChange = {},
        onRename = { _, _ -> },
        onSelect = {},
        accountActions = AccountActions(),
    )
}

@Preview(name = "Cars sheet, demo, dark")
@Composable
private fun CarsSheetDarkPreview() = PreviewSurface(darkTheme = true) {
    CarsSheetContent(
        cars = listOf(micra, leaf),
        selectedVin = micra.vin,
        accounts = AccountsUi(brands = listOf(Brand.DEMO)),
        distanceUnit = DistanceUnit.MILES,
        onDistanceUnitChange = {},
        onRename = { _, _ -> },
        onSelect = {},
        accountActions = AccountActions(),
    )
}

@Preview(name = "Cars sheet, two makers, light", heightDp = 1100)
@Composable
private fun CarsSheetTwoMakersPreview() = PreviewSurface {
    CarsSheetContent(
        cars = listOf(micra, zoe),
        selectedVin = zoe.vin,
        accounts = AccountsUi(brands = listOf(Brand.NISSAN, Brand.RENAULT)),
        distanceUnit = DistanceUnit.MILES,
        onDistanceUnitChange = {},
        onRename = { _, _ -> },
        onSelect = {},
        accountActions = AccountActions(),
    )
}

@Preview(name = "Cars sheet, one maker's cars failed, dark", heightDp = 1100)
@Composable
private fun CarsSheetFailedMakerDarkPreview() = PreviewSurface(darkTheme = true) {
    CarsSheetContent(
        cars = listOf(micra),
        selectedVin = micra.vin,
        accounts = AccountsUi(brands = listOf(Brand.NISSAN, Brand.HYUNDAI), failed = setOf(Brand.HYUNDAI)),
        distanceUnit = DistanceUnit.KILOMETRES,
        onDistanceUnitChange = {},
        onRename = { _, _ -> },
        onSelect = {},
        accountActions = AccountActions(),
    )
}

@Preview(name = "Cars sheet, one maker, light")
@Composable
private fun CarsSheetOneMakerPreview() = PreviewSurface {
    CarsSheetContent(
        cars = listOf(micra),
        selectedVin = micra.vin,
        accounts = AccountsUi(brands = listOf(Brand.NISSAN)),
        distanceUnit = DistanceUnit.MILES,
        onDistanceUnitChange = {},
        onRename = { _, _ -> },
        onSelect = {},
        accountActions = AccountActions(),
    )
}

@Preview(name = "Miles")
@Composable
private fun MilesPreview() = PreviewSurface {
    CarScreen(micraCharging.copy(distanceUnit = DistanceUnit.MILES), CarActions())
}

@Preview(name = "Font scale 1.5", widthDp = 360, heightDp = 2000, fontScale = 1.5f)
@Composable
private fun LargeFontPreview() = PreviewSurface { CarScreen(micraCharging, CarActions()) }

@Preview(name = "Landscape", widthDp = 840, heightDp = 400)
@Composable
private fun LandscapePreview() = PreviewSurface { CarScreen(micraCharging, CarActions()) }
