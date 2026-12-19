package dev.davwheat.kamereonbrowser.charge.impl

// Nissan endpoints don't report the power, and batteryCapacity arrives in kWh on some cars and in Wh on others.
private const val WATT_HOURS_THRESHOLD = 1_000.0
private const val MIN_PLAUSIBLE_KW = 0.5
private const val MAX_PLAUSIBLE_KW = 400.0

internal fun capacityInKwh(capacity: Double): Double =
    if (capacity > WATT_HOURS_THRESHOLD) capacity / 1_000.0 else capacity

internal fun estimateChargingPowerKw(
    capacity: Double?,
    limitPercent: Int?,
    levelPercent: Int?,
    remainingMinutes: Int?,
): Double? {
    if (capacity == null || limitPercent == null || levelPercent == null || remainingMinutes == null) return null
    if (capacity <= 0.0 || remainingMinutes <= 0 || limitPercent <= levelPercent) return null

    val energyToAddKwh = capacityInKwh(capacity) * (limitPercent - levelPercent) / 100.0
    val power = energyToAddKwh / (remainingMinutes / 60.0)
    return power.takeIf { it in MIN_PLAUSIBLE_KW..MAX_PLAUSIBLE_KW }
}
