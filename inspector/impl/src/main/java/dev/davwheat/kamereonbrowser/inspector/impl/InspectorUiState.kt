package dev.davwheat.kamereonbrowser.inspector.impl

import androidx.compose.runtime.Immutable
import dev.davwheat.kamereonbrowser.data.model.ApiCall

@Immutable
data class InspectorUiState(val calls: List<ApiCall> = emptyList()) {
    val failedCount: Int get() = calls.count { it.isFailed }

    fun find(callId: Long): ApiCall? = calls.firstOrNull { it.id == callId }
}
