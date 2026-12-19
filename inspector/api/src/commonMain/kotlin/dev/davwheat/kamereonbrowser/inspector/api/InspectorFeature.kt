package dev.davwheat.kamereonbrowser.inspector.api

import androidx.compose.runtime.Composable

interface InspectorFeature {
    /** The log of every API call, with the status of each. */
    @Composable
    fun Content(onOpenCall: (callId: Long) -> Unit)

    /** One call in full: the request line, the status, the timing, and the redacted response. */
    @Composable
    fun CallDetail(callId: Long, onBack: () -> Unit)
}
