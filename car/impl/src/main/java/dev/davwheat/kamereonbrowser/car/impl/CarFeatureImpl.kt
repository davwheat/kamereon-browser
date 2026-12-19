package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.runtime.Composable
import dev.davwheat.kamereonbrowser.car.api.CarFeature
import javax.inject.Inject

class CarFeatureImpl @Inject constructor() : CarFeature {
    @Composable
    override fun Content(onOpenCharge: () -> Unit, onOpenClimate: () -> Unit) {
        CarRoute(onOpenCharge = onOpenCharge, onOpenClimate = onOpenClimate)
    }
}
