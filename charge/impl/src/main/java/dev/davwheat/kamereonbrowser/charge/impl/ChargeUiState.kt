package dev.davwheat.kamereonbrowser.charge.impl

import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.ChargeLimit
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.valueOrNull
import java.time.Instant

data class ChargeUiState(
    val vehicleName: String? = null,
    val battery: Loadable<BatteryStatus> = Loadable.Idle,
    val chargeLimit: Loadable<ChargeLimit> = Loadable.Idle,
    val assumedChargeLimit: Int? = null,
    val history: Loadable<ChargeHistory> = Loadable.Idle,
    val commands: Map<CommandKind, CommandProgress> = emptyMap(),
    val confirmation: ChargeConfirmation? = null,
    val isRefreshing: Boolean = false,
) {
    val updatedAt: Instant?
        get() = when (val loadable = battery) {
            is Loadable.Ready -> loadable.value.updatedAt ?: loadable.fetchedAt
            is Loadable.Failed -> loadable.stale?.updatedAt
            else -> null
        }

    val effectiveLimit: EffectiveLimit?
        get() {
            val reported = chargeLimit.valueOrNull?.stopAtPercent
            return when {
                reported != null -> EffectiveLimit(reported, assumed = false)
                assumedChargeLimit != null -> EffectiveLimit(assumedChargeLimit, assumed = true)
                else -> null
            }
        }

    val estimatedPowerKw: Double?
        get() {
            val status = battery.valueOrNull?.takeIf { it.isCharging } ?: return null
            return estimateChargingPowerKw(
                capacity = status.capacity,
                limitPercent = effectiveLimit?.percent,
                levelPercent = status.levelPercent,
                remainingMinutes = status.remainingMinutes,
            )
        }

    fun progressOf(kind: CommandKind): CommandProgress? = commands[kind]

    fun isBusy(kind: CommandKind): Boolean = commands[kind].isInFlight
}

data class EffectiveLimit(val percent: Int, val assumed: Boolean)

sealed interface ChargeConfirmation {
    data object Started : ChargeConfirmation

    data object Stopped : ChargeConfirmation

    data class LimitSet(val percent: Int) : ChargeConfirmation
}

internal val CommandProgress?.isInFlight: Boolean
    get() = this is CommandProgress.Sending || this is CommandProgress.WaitingForCar
