package dev.davwheat.kamereonbrowser.inspector.impl.preview

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.davwheat.kamereonbrowser.inspector.impl.InspectorUiState
import dev.davwheat.kamereonbrowser.inspector.impl.detail.CallDetailScreen
import dev.davwheat.kamereonbrowser.inspector.impl.log.CallFilter
import dev.davwheat.kamereonbrowser.inspector.impl.log.LogScreen
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme

@Preview(name = "Log, light", showBackground = true)
@Preview(name = "Log, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LogMixedPreview() = PreviewFrame {
    LogScreen(
        state = InspectorUiState(PreviewCalls),
        filter = CallFilter.All,
        onFilterChange = {},
        onOpenCall = {},
        onClear = {},
    )
}

@Preview(name = "Log, failed filter", showBackground = true)
@Composable
private fun LogFailedPreview() = PreviewFrame {
    LogScreen(
        state = InspectorUiState(PreviewCalls),
        filter = CallFilter.Failed,
        onFilterChange = {},
        onOpenCall = {},
        onClear = {},
    )
}

@Preview(name = "Log empty, light", showBackground = true)
@Preview(name = "Log empty, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LogEmptyPreview() = PreviewFrame {
    LogScreen(
        state = InspectorUiState(),
        filter = CallFilter.All,
        onFilterChange = {},
        onOpenCall = {},
        onClear = {},
    )
}

@Preview(name = "Detail 200, light", showBackground = true)
@Preview(name = "Detail 200, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetailOkPreview() = PreviewFrame {
    CallDetailScreen(call = PreviewBatteryCall, onBack = {})
}

@Preview(name = "Detail 403, light", showBackground = true)
@Preview(name = "Detail 403, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DetailForbiddenPreview() = PreviewFrame {
    CallDetailScreen(call = PreviewForbiddenCall, onBack = {})
}

@Preview(name = "Detail network failure", showBackground = true)
@Composable
private fun DetailFailurePreview() = PreviewFrame {
    CallDetailScreen(call = PreviewNetworkFailureCall, onBack = {})
}

@Preview(name = "Detail gone", showBackground = true)
@Composable
private fun DetailGonePreview() = PreviewFrame {
    CallDetailScreen(call = null, onBack = {})
}

@Composable
private fun PreviewFrame(content: @Composable () -> Unit) {
    KamereonTheme(content = content)
}
