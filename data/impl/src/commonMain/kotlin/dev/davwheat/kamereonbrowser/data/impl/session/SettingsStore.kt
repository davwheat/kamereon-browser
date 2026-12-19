package dev.davwheat.kamereonbrowser.data.impl.session

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dev.davwheat.kamereonbrowser.data.impl.di.SettingsPreferences
import dev.davwheat.kamereonbrowser.data.model.Section
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Per-account settings on the device. Signing out of an account forgets its cars' settings; the last sign-out clears them all. */
public interface SettingsStore {
    suspend fun selectedVin(): String?

    suspend fun setSelectedVin(vin: String?)

    fun assumedChargeLimit(vin: String): Flow<Int?>

    suspend fun setAssumedChargeLimit(vin: String, percent: Int?)

    fun customNames(): Flow<Map<String, String>>

    suspend fun setCustomName(vin: String, name: String?)

    suspend fun unsupportedSections(vin: String): Set<Section>

    suspend fun setUnsupported(vin: String, section: Section, unsupported: Boolean)

    /** Forgets everything kept for [vins], and the selection when it's one of them. */
    suspend fun forget(vins: Set<String>)

    suspend fun clear()
}

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class DataStoreSettingsStore(
    @param:SettingsPreferences private val dataStore: DataStore<Preferences>,
) : SettingsStore {
    override suspend fun selectedVin(): String? = dataStore.data.first()[SELECTED_VIN]

    override suspend fun setSelectedVin(vin: String?) {
        dataStore.edit { if (vin == null) it.remove(SELECTED_VIN) else it[SELECTED_VIN] = vin }
    }

    override fun assumedChargeLimit(vin: String): Flow<Int?> =
        dataStore.data.map { it[assumedLimitKey(vin)] }.distinctUntilChanged()

    override suspend fun setAssumedChargeLimit(vin: String, percent: Int?) {
        dataStore.edit { if (percent == null) it.remove(assumedLimitKey(vin)) else it[assumedLimitKey(vin)] = percent }
    }

    override fun customNames(): Flow<Map<String, String>> =
        dataStore.data
            .map { preferences ->
                preferences.asMap().entries
                    .filter { it.key.name.startsWith(CUSTOM_NAME_PREFIX) }
                    .associate { it.key.name.removePrefix(CUSTOM_NAME_PREFIX) to it.value as String }
            }
            .distinctUntilChanged()

    override suspend fun setCustomName(vin: String, name: String?) {
        dataStore.edit { if (name == null) it.remove(customNameKey(vin)) else it[customNameKey(vin)] = name }
    }

    override suspend fun unsupportedSections(vin: String): Set<Section> =
        dataStore.data.first()[unsupportedKey(vin)].orEmpty()
            .mapNotNull { name -> Section.entries.firstOrNull { it.name == name } }
            .toSet()

    override suspend fun setUnsupported(vin: String, section: Section, unsupported: Boolean) {
        dataStore.edit {
            val current = it[unsupportedKey(vin)].orEmpty()
            it[unsupportedKey(vin)] = if (unsupported) current + section.name else current - section.name
        }
    }

    override suspend fun forget(vins: Set<String>) {
        if (vins.isEmpty()) return
        dataStore.edit { preferences ->
            if (preferences[SELECTED_VIN] in vins) preferences.remove(SELECTED_VIN)
            vins.forEach { vin ->
                preferences.remove(assumedLimitKey(vin))
                preferences.remove(customNameKey(vin))
                preferences.remove(unsupportedKey(vin))
            }
        }
    }

    override suspend fun clear() {
        dataStore.edit { it.clear() }
    }

    private companion object {
        val SELECTED_VIN = stringPreferencesKey("selected_vin")

        fun assumedLimitKey(vin: String) = intPreferencesKey("assumed_charge_limit_$vin")

        const val CUSTOM_NAME_PREFIX = "custom_name_"

        fun customNameKey(vin: String) = stringPreferencesKey(CUSTOM_NAME_PREFIX + vin)

        fun unsupportedKey(vin: String) = stringSetPreferencesKey("unsupported_sections_$vin")
    }
}
