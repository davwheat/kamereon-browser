package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.runtime.Composable
import dev.davwheat.kamereonbrowser.data.model.VehicleLocation

/** Shows a position in the platform's maps app, with a pin labelled [label]. */
internal fun interface MapOpener {
    /** Calls [onUnavailable] when nothing on the device can show the map. */
    fun open(location: VehicleLocation, label: String, onUnavailable: () -> Unit)
}

@Composable
internal expect fun rememberMapOpener(): MapOpener
