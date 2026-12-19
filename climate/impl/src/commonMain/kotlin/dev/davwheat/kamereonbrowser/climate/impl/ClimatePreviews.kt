package dev.davwheat.kamereonbrowser.climate.impl

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.ClimateStatus
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val previewNow: Instant = Clock.System.now()

private fun ready(status: ClimateStatus) = Loadable.Ready(status, fetchedAt = previewNow)

private val offWithCabin = ClimateUiState(
    carName = "Micra",
    climate = ready(
        ClimateStatus(
            state = ClimateState.OFF,
            internalTemperatureC = 8.6,
            targetTemperatureC = null,
            externalTemperatureC = 6.0,
            updatedAt = previewNow - 12.minutes,
        ),
    ),
    lowBatteryPercent = 14,
)

private val on = ClimateUiState(
    carName = "Leaf",
    climate = ready(
        ClimateStatus(
            state = ClimateState.ON,
            internalTemperatureC = 19.2,
            targetTemperatureC = 22.0,
            externalTemperatureC = 4.0,
            updatedAt = previewNow - 2.minutes,
        ),
    ),
    targetTemperatureC = 22.0,
)

private val onWithoutCabin = ClimateUiState(
    carName = "Leaf",
    climate = ready(
        ClimateStatus(
            state = ClimateState.ON,
            internalTemperatureC = null,
            targetTemperatureC = null,
            externalTemperatureC = null,
            updatedAt = previewNow - 1.hours,
        ),
    ),
)

private val waitingForCar = offWithCabin.copy(
    lowBatteryPercent = null,
    climateCommand = CommandUi(CommandKind.CLIMATE_START, CommandProgress.WaitingForCar(actionId = "preview")),
)

private val unsupported = ClimateUiState(carName = "e-NV200", climate = Loadable.Unsupported(status = 403))

@Composable
private fun Preview(state: ClimateUiState) {
    KamereonTheme(dynamicColor = false) {
        ClimateScreen(state = state, actions = ClimateActions())
    }
}

@PreviewLightDark
@Composable
private fun OffWithCabinPreview() = Preview(offWithCabin)

@PreviewLightDark
@Composable
private fun OnPreview() = Preview(on)

@PreviewLightDark
@Composable
private fun OnWithoutCabinPreview() = Preview(onWithoutCabin)

@PreviewLightDark
@Composable
private fun WaitingForCarPreview() = Preview(waitingForCar)

@PreviewLightDark
@Composable
private fun UnsupportedPreview() = Preview(unsupported)

@Preview(name = "Landscape", device = "spec:width=891dp,height=411dp,orientation=landscape")
@Composable
private fun LandscapePreview() = Preview(on)

@Preview(name = "Font scale 1.5", fontScale = 1.5f, widthDp = 360)
@Composable
private fun LargeFontPreview() = Preview(offWithCabin)
