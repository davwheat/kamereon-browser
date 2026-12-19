package dev.davwheat.kamereonbrowser.charge.impl

import androidx.compose.runtime.Composable
import dev.davwheat.kamereonbrowser.charge.api.ChargeFeature
import dev.davwheat.kamereonbrowser.charge.impl.ui.ChargeRoute
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

@Inject
@ContributesBinding(AppScope::class)
@SingleIn(AppScope::class)
class ChargeFeatureImpl : ChargeFeature {
    @Composable
    override fun Content() {
        ChargeRoute()
    }
}
