package dev.davwheat.kamereonbrowser.inspector.impl.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.model.ApiCall
import dev.davwheat.kamereonbrowser.inspector.impl.StatusClass
import dev.davwheat.kamereonbrowser.inspector.impl.resources.Res
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_duration_ms
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_label_duration
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_label_host
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_label_time
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_label_url
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_no_response
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_status_description
import dev.davwheat.kamereonbrowser.inspector.impl.statusClass
import dev.davwheat.kamereonbrowser.inspector.impl.statusMeaning
import dev.davwheat.kamereonbrowser.ui.format.formatDateTime
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_cloud_off
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SummaryGroup(call: ApiCall, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            StatusHero(call)
            SummaryRow(stringResource(Res.string.inspector_label_url), call.maskedUrl, verbatim = true)
            SummaryRow(stringResource(Res.string.inspector_label_host), call.host, verbatim = true)
            SummaryRow(stringResource(Res.string.inspector_label_time), formatDateTime(call.at).orEmpty())
            SummaryRow(
                stringResource(Res.string.inspector_label_duration),
                stringResource(Res.string.inspector_duration_ms, call.durationMs.toString()),
            )
        }
    }
}

@Composable
private fun StatusHero(call: ApiCall) {
    val meaning = stringResource(statusMeaning(call.status))
    val status = call.status
    val description = if (status == null) {
        meaning
    } else {
        stringResource(Res.string.inspector_status_description, status, meaning)
    }
    val numeralColor: Color = when (call.statusClass) {
        StatusClass.Success -> MaterialTheme.colorScheme.primary
        StatusClass.Redirect -> MaterialTheme.colorScheme.onSurface
        StatusClass.Failure -> MaterialTheme.colorScheme.error
    }
    Column(
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        if (status == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Icon(
                    painter = painterResource(UiRes.drawable.sym_cloud_off),
                    contentDescription = null,
                    tint = numeralColor,
                    modifier = Modifier.size(40.dp),
                )
                Text(
                    text = stringResource(Res.string.inspector_no_response),
                    style = MaterialTheme.typography.headlineMedium,
                    color = numeralColor,
                )
            }
        } else {
            Text(text = status.toString(), style = KamereonTheme.type.numeralLarge, color = numeralColor)
            Text(
                text = meaning,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, verbatim: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = if (verbatim) KamereonTheme.type.code else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
