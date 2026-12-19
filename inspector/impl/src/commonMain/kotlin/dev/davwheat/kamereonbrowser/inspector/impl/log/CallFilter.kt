package dev.davwheat.kamereonbrowser.inspector.impl.log

import dev.davwheat.kamereonbrowser.data.model.ApiCall
import dev.davwheat.kamereonbrowser.inspector.impl.isCommand
import dev.davwheat.kamereonbrowser.inspector.impl.isFailed

internal enum class CallFilter {
    All,
    Failed,
    Commands;

    fun apply(calls: List<ApiCall>): List<ApiCall> = when (this) {
        All -> calls
        Failed -> calls.filter { it.isFailed }
        Commands -> calls.filter { it.isCommand }
    }
}
