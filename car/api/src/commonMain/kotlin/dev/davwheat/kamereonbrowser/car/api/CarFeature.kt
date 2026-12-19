package dev.davwheat.kamereonbrowser.car.api

import androidx.compose.runtime.Composable

interface CarFeature {
    /**
     * The overview of the selected car, with the car switcher and the accounts. [onAddAccount] opens the sign-in flow
     * for another maker.
     */
    @Composable
    fun Content(onOpenCharge: () -> Unit, onOpenClimate: () -> Unit, onAddAccount: () -> Unit)
}
