package dev.davwheat.kamereonbrowser.data.impl.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.davwheat.kamereonbrowser.data.DisplayPreferencesRepository
import dev.davwheat.kamereonbrowser.data.DistanceUnit
import dev.davwheat.kamereonbrowser.data.impl.di.DisplayPreferences
import dev.davwheat.kamereonbrowser.providers.api.ApplicationScope
import dev.davwheat.kamereonbrowser.providers.net.platform.deviceLocale
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class DisplayPreferencesRepositoryImpl(
    @param:DisplayPreferences private val dataStore: DataStore<Preferences>,
    @ApplicationScope scope: CoroutineScope,
) : DisplayPreferencesRepository {
    private val regionDefault = defaultDistanceUnit(deviceLocale().country)

    override val distanceUnit: StateFlow<DistanceUnit> = dataStore.data
        .map { preferences -> preferences[DISTANCE_UNIT].toDistanceUnit() ?: regionDefault }
        .stateIn(scope, SharingStarted.Eagerly, regionDefault)

    override suspend fun setDistanceUnit(unit: DistanceUnit) {
        dataStore.edit { it[DISTANCE_UNIT] = unit.name }
    }

    private fun String?.toDistanceUnit(): DistanceUnit? = DistanceUnit.entries.firstOrNull { it.name == this }

    private companion object {
        val DISTANCE_UNIT = stringPreferencesKey("distance_unit")
    }
}

private val MILE_COUNTRIES = setOf("GB", "US", "LR", "MM")

/** The unit that road signs use in the country with the ISO 3166 [countryCode]. */
internal fun defaultDistanceUnit(countryCode: String): DistanceUnit =
    if (countryCode.uppercase() in MILE_COUNTRIES) DistanceUnit.MILES else DistanceUnit.KILOMETRES
