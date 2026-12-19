package dev.davwheat.kamereonbrowser.data

import kotlinx.coroutines.flow.StateFlow

enum class DistanceUnit { KILOMETRES, MILES }

/** How the owner wants readings shown. Kept on the device, and kept across sign-out. */
interface DisplayPreferencesRepository {
    val distanceUnit: StateFlow<DistanceUnit>

    suspend fun setDistanceUnit(unit: DistanceUnit)
}
