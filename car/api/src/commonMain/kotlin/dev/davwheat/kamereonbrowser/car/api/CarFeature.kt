package dev.davwheat.kamereonbrowser.car.api

import androidx.compose.runtime.Composable

interface CarFeature {
    /** The overview of the selected car, with the car switcher and the account actions. */
    @Composable
    fun Content(onOpenCharge: () -> Unit, onOpenClimate: () -> Unit)
}
