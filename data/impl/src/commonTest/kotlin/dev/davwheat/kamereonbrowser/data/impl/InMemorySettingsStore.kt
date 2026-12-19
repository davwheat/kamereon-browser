package dev.davwheat.kamereonbrowser.data.impl

import dev.davwheat.kamereonbrowser.data.impl.session.SettingsStore
import dev.davwheat.kamereonbrowser.data.model.Section
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal class InMemorySettingsStore : SettingsStore {
    var selected: String? = null
        private set
    private val limits = MutableStateFlow<Map<String, Int>>(emptyMap())
    val unsupported = mutableMapOf<String, MutableSet<Section>>()

    override suspend fun selectedVin(): String? = selected

    override suspend fun setSelectedVin(vin: String?) {
        selected = vin
    }

    override fun assumedChargeLimit(vin: String): Flow<Int?> = limits.map { it[vin] }

    override suspend fun setAssumedChargeLimit(vin: String, percent: Int?) {
        limits.value = if (percent == null) limits.value - vin else limits.value + (vin to percent)
    }

    private val names = MutableStateFlow<Map<String, String>>(emptyMap())

    override fun customNames(): Flow<Map<String, String>> = names

    override suspend fun setCustomName(vin: String, name: String?) {
        names.value = if (name == null) names.value - vin else names.value + (vin to name)
    }

    override suspend fun unsupportedSections(vin: String): Set<Section> = unsupported[vin].orEmpty().toSet()

    override suspend fun setUnsupported(vin: String, section: Section, unsupported: Boolean) {
        val set = this.unsupported.getOrPut(vin) { mutableSetOf() }
        if (unsupported) set += section else set -= section
    }

    override suspend fun forget(vins: Set<String>) {
        if (selected in vins) selected = null
        limits.value = limits.value - vins
        names.value = names.value - vins
        vins.forEach { unsupported.remove(it) }
    }

    val customNamesNow: Map<String, String>
        get() = names.value

    override suspend fun clear() {
        selected = null
        limits.value = emptyMap()
        names.value = emptyMap()
        unsupported.clear()
    }
}
