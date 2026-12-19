package dev.davwheat.kamereonbrowser.inspector.impl.detail

import android.content.res.Resources
import dev.davwheat.kamereonbrowser.data.model.ApiCall
import dev.davwheat.kamereonbrowser.inspector.impl.R
import dev.davwheat.kamereonbrowser.ui.format.formatDateTime

internal fun ApiCall.toPlainText(resources: Resources): String = buildString {
    fun field(label: Int, value: String) = appendLine(resources.getString(R.string.inspector_dump_line, resources.getString(label), value))

    field(R.string.inspector_label_method, method)
    field(R.string.inspector_label_url, maskedUrl)
    field(R.string.inspector_label_host, host)
    field(R.string.inspector_label_status, status?.toString() ?: resources.getString(R.string.inspector_no_response))
    field(R.string.inspector_label_duration, resources.getString(R.string.inspector_duration_ms, durationMs))
    field(R.string.inspector_label_time, formatDateTime(at).orEmpty())
    failure?.let { field(R.string.inspector_label_failure, it) }
    appendLine()
    append(responseBody ?: resources.getString(R.string.inspector_no_body))
}
