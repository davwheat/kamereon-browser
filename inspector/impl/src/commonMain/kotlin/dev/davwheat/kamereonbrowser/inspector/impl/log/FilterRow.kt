package dev.davwheat.kamereonbrowser.inspector.impl.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import dev.davwheat.kamereonbrowser.inspector.impl.resources.Res
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_filter_all
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_filter_commands
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_filter_failed
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FilterRow(
    selected: CallFilter,
    onSelect: (CallFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        CallFilter.entries.forEachIndexed { index, filter ->
            val shapes = when (index) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                CallFilter.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ToggleButton(
                checked = filter == selected,
                onCheckedChange = { onSelect(filter) },
                shapes = shapes,
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
            ) {
                Text(text = stringResource(filter.label), maxLines = 1)
            }
        }
    }
}

private val CallFilter.label: StringResource
    get() = when (this) {
        CallFilter.All -> Res.string.inspector_filter_all
        CallFilter.Failed -> Res.string.inspector_filter_failed
        CallFilter.Commands -> Res.string.inspector_filter_commands
    }
