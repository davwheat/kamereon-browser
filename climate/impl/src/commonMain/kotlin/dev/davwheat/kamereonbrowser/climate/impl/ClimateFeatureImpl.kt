package dev.davwheat.kamereonbrowser.climate.impl

import androidx.compose.runtime.Composable
import dev.davwheat.kamereonbrowser.climate.api.ClimateFeature
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

@Inject
@ContributesBinding(AppScope::class)
@SingleIn(AppScope::class)
class ClimateFeatureImpl : ClimateFeature {
    @Composable
    override fun Content() {
        ClimateRoute()
    }
}
