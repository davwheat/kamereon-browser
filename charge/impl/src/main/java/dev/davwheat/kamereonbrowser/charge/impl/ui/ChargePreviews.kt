package dev.davwheat.kamereonbrowser.charge.impl.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.davwheat.kamereonbrowser.charge.impl.ChargeUiState
import dev.davwheat.kamereonbrowser.charge.impl.buildChargeHistory
import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.ChargeLimit
import dev.davwheat.kamereonbrowser.data.model.ChargeSession
import dev.davwheat.kamereonbrowser.data.model.ChargingState
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.PlugState
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

private val PreviewNow: Instant = Instant.parse("2026-12-19T18:30:00Z")

private fun battery(
    level: Int,
    plug: PlugState,
    charging: ChargingState,
    remainingMinutes: Int? = null,
    capacity: Double? = null,
) = BatteryStatus(
    levelPercent = level,
    rangeKm = level * 3,
    rangeHvacOnKm = null,
    temperatureC = 14,
    plug = plug,
    charging = charging,
    remainingMinutes = remainingMinutes,
    chargePowerLevel = null,
    capacity = capacity,
    availableEnergy = null,
    barLevel = null,
    updatedAt = PreviewNow - Duration.ofMinutes(5),
)

private fun sessions(count: Int): List<ChargeSession> = List(count) { index ->
    val start = PreviewNow - Duration.ofHours(20L + index * 61L)
    val startLevel = 20 + (index * 7) % 40
    val minutes = 90 + (index * 37) % 300
    ChargeSession(
        start = start,
        end = start + Duration.ofMinutes(minutes.toLong()),
        durationMinutes = minutes,
        startLevelPercent = startLevel,
        endLevelPercent = if (index % 5 == 0) 100 else 80,
        energyKwh = if (index % 9 == 4) null else (80 - startLevel) * 0.39,
    )
}

private fun ready(sessions: List<ChargeSession>) =
    Loadable.Ready(buildChargeHistory(sessions, PreviewNow, ZoneId.of("Europe/London")), PreviewNow)

private val ChargingPreviewState = ChargeUiState(
    vehicleName = "Leaf",
    battery = Loadable.Ready(
        battery(54, PlugState.PLUGGED_IN, ChargingState.CHARGING, remainingMinutes = 125, capacity = 40.0),
        PreviewNow,
    ),
    chargeLimit = Loadable.Ready(ChargeLimit(stopAtPercent = 90, notifyAtPercent = 20), PreviewNow),
    history = ready(sessions(6)),
)

private val PluggedInState = ChargeUiState(
    vehicleName = "Leaf",
    battery = Loadable.Ready(battery(38, PlugState.PLUGGED_IN, ChargingState.NOT_CHARGING), PreviewNow),
    chargeLimit = Loadable.Ready(ChargeLimit(stopAtPercent = 80, notifyAtPercent = 20), PreviewNow),
    commands = mapOf(CommandKind.CHARGE_START to CommandProgress.WaitingForCar("action-1")),
    history = ready(sessions(4)),
)

private val UnpluggedState = ChargeUiState(
    vehicleName = "Micra",
    battery = Loadable.Ready(battery(71, PlugState.UNKNOWN, ChargingState.NOT_CHARGING), PreviewNow),
    chargeLimit = Loadable.Unsupported(403),
    history = Loadable.Empty("No charge history"),
)

private val LongHistoryState = ChargeUiState(
    vehicleName = "Leaf",
    battery = Loadable.Ready(battery(80, PlugState.PLUGGED_IN, ChargingState.ENDED), PreviewNow),
    chargeLimit = Loadable.Unsupported(403),
    assumedChargeLimit = 80,
    history = ready(sessions(120)),
)

@Composable
private fun Preview(state: ChargeUiState) {
    KamereonTheme(dynamicColor = false) { ChargeScreen(state = state, actions = ChargeActions()) }
}

@Preview(name = "Charging, light", widthDp = 360, heightDp = 900)
@Preview(name = "Charging, dark", widthDp = 360, heightDp = 900, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ChargingPreview() = Preview(ChargingPreviewState)

@Preview(name = "Plugged in, light", widthDp = 360, heightDp = 900)
@Preview(name = "Plugged in, dark", widthDp = 360, heightDp = 900, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PluggedInPreview() = Preview(PluggedInState)

@Preview(name = "Unplugged, light", widthDp = 360, heightDp = 900)
@Preview(name = "Unplugged, dark", widthDp = 360, heightDp = 900, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun UnpluggedPreview() = Preview(UnpluggedState)

@Preview(name = "Long history, light", widthDp = 360, heightDp = 1400)
@Preview(name = "Long history, dark", widthDp = 360, heightDp = 1400, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LongHistoryPreview() = Preview(LongHistoryState)

@Preview(name = "Charging, font scale 1.5", widthDp = 360, heightDp = 1200, fontScale = 1.5f)
@Composable
private fun LargeFontPreview() = Preview(ChargingPreviewState)
