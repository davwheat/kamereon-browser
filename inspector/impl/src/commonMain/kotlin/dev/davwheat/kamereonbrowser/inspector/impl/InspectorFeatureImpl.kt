package dev.davwheat.kamereonbrowser.inspector.impl

import androidx.compose.runtime.Composable
import dev.davwheat.kamereonbrowser.inspector.api.InspectorFeature
import dev.davwheat.kamereonbrowser.inspector.impl.detail.CallDetailRoute
import dev.davwheat.kamereonbrowser.inspector.impl.log.LogRoute
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

@Inject
@ContributesBinding(AppScope::class)
@SingleIn(AppScope::class)
class InspectorFeatureImpl : InspectorFeature {
    @Composable
    override fun Content(onOpenCall: (callId: Long) -> Unit) {
        LogRoute(onOpenCall = onOpenCall)
    }

    @Composable
    override fun CallDetail(callId: Long, onBack: () -> Unit) {
        CallDetailRoute(callId = callId, onBack = onBack)
    }
}
