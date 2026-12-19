package dev.davwheat.kamereonbrowser.inspector.impl.detail

import dev.davwheat.kamereonbrowser.data.model.ApiCall
import dev.davwheat.kamereonbrowser.inspector.impl.resources.Res
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_dump_line
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_duration_ms
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_label_duration
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_label_failure
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_label_host
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_label_method
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_label_status
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_label_time
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_label_url
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_no_body
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_no_response
import dev.davwheat.kamereonbrowser.ui.format.formatDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

internal suspend fun ApiCall.toPlainText(): String {
    val fields = buildList {
        add(Res.string.inspector_label_method to method)
        add(Res.string.inspector_label_url to maskedUrl)
        add(Res.string.inspector_label_host to host)
        add(Res.string.inspector_label_status to (status?.toString() ?: getString(Res.string.inspector_no_response)))
        add(Res.string.inspector_label_duration to getString(Res.string.inspector_duration_ms, durationMs.toString()))
        add(Res.string.inspector_label_time to formatDateTime(at).orEmpty())
        failure?.let { add(Res.string.inspector_label_failure to it) }
    }
    val body = responseBody ?: getString(Res.string.inspector_no_body)
    return buildString {
        fields.forEach { (label, value) -> appendLine(dumpLine(label, value)) }
        appendLine()
        append(body)
    }
}

private suspend fun dumpLine(label: StringResource, value: String): String =
    getString(Res.string.inspector_dump_line, getString(label), value)
