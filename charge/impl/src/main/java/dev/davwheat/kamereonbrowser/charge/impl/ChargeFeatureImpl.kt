package dev.davwheat.kamereonbrowser.charge.impl

import androidx.compose.runtime.Composable
import dev.davwheat.kamereonbrowser.charge.api.ChargeFeature
import dev.davwheat.kamereonbrowser.charge.impl.ui.ChargeRoute
import javax.inject.Inject

class ChargeFeatureImpl @Inject constructor() : ChargeFeature {
    @Composable
    override fun Content() {
        ChargeRoute()
    }
}
