package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.runtime.Composable
import dev.davwheat.kamereonbrowser.car.api.CarFeature
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

@Inject
@ContributesBinding(AppScope::class)
@SingleIn(AppScope::class)
class CarFeatureImpl : CarFeature {
    @Composable
    override fun Content(onOpenCharge: () -> Unit, onOpenClimate: () -> Unit, onAddAccount: () -> Unit) {
        CarRoute(onOpenCharge = onOpenCharge, onOpenClimate = onOpenClimate, onAddAccount = onAddAccount)
    }
}
