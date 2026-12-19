package dev.davwheat.kamereonbrowser.climate.impl

import androidx.compose.runtime.Composable
import dev.davwheat.kamereonbrowser.climate.api.ClimateFeature
import javax.inject.Inject

class ClimateFeatureImpl @Inject constructor() : ClimateFeature {
    @Composable
    override fun Content() {
        ClimateRoute()
    }
}
