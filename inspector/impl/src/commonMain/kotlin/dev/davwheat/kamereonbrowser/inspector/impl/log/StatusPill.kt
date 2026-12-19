package dev.davwheat.kamereonbrowser.inspector.impl.log

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.model.ApiCall
import dev.davwheat.kamereonbrowser.inspector.impl.StatusClass
import dev.davwheat.kamereonbrowser.inspector.impl.statusClass
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_cloud_off
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun StatusPill(call: ApiCall, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (call.statusClass) {
        StatusClass.Success -> scheme.secondaryContainer to scheme.onSecondaryContainer
        StatusClass.Redirect -> scheme.surfaceContainerHighest to scheme.onSurface
        StatusClass.Failure -> scheme.errorContainer to scheme.onErrorContainer
    }
    Surface(
        modifier = modifier.widthIn(min = 56.dp).heightIn(min = 36.dp),
        shape = MaterialTheme.shapes.small,
        color = container,
        contentColor = content,
    ) {
        Box(contentAlignment = Alignment.Center) {
            val status = call.status
            if (status == null) {
                Icon(
                    painter = painterResource(UiRes.drawable.sym_cloud_off),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Text(text = status.toString(), style = KamereonTheme.type.codeEmphasized, maxLines = 1)
            }
        }
    }
}
