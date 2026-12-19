package dev.davwheat.kamereonbrowser.inspector.impl.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.davwheat.kamereonbrowser.inspector.impl.InspectorUiState
import dev.davwheat.kamereonbrowser.inspector.impl.detail.CallDetailScreen
import dev.davwheat.kamereonbrowser.inspector.impl.log.CallFilter
import dev.davwheat.kamereonbrowser.inspector.impl.log.LogScreen
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme

@Preview(name = "Log, light", showBackground = true)
@Composable
private fun LogMixedLightPreview() = PreviewFrame(darkTheme = false) {
    LogScreen(
        state = InspectorUiState(PreviewCalls),
        filter = CallFilter.All,
        onFilterChange = {},
        onOpenCall = {},
        onClear = {},
    )
}

@Preview(name = "Log, dark", showBackground = true)
@Composable
private fun LogMixedDarkPreview() = PreviewFrame(darkTheme = true) {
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
private fun LogFailedPreview() = PreviewFrame(darkTheme = false) {
    LogScreen(
        state = InspectorUiState(PreviewCalls),
        filter = CallFilter.Failed,
        onFilterChange = {},
        onOpenCall = {},
        onClear = {},
    )
}

@Preview(name = "Log empty, light", showBackground = true)
@Composable
private fun LogEmptyLightPreview() = PreviewFrame(darkTheme = false) {
    LogScreen(
        state = InspectorUiState(),
        filter = CallFilter.All,
        onFilterChange = {},
        onOpenCall = {},
        onClear = {},
    )
}

@Preview(name = "Log empty, dark", showBackground = true)
@Composable
private fun LogEmptyDarkPreview() = PreviewFrame(darkTheme = true) {
    LogScreen(
        state = InspectorUiState(),
        filter = CallFilter.All,
        onFilterChange = {},
        onOpenCall = {},
        onClear = {},
    )
}

@Preview(name = "Detail 200, light", showBackground = true)
@Composable
private fun DetailOkLightPreview() = PreviewFrame(darkTheme = false) {
    CallDetailScreen(call = PreviewBatteryCall, onBack = {})
}

@Preview(name = "Detail 200, dark", showBackground = true)
@Composable
private fun DetailOkDarkPreview() = PreviewFrame(darkTheme = true) {
    CallDetailScreen(call = PreviewBatteryCall, onBack = {})
}

@Preview(name = "Detail 403, light", showBackground = true)
@Composable
private fun DetailForbiddenLightPreview() = PreviewFrame(darkTheme = false) {
    CallDetailScreen(call = PreviewForbiddenCall, onBack = {})
}

@Preview(name = "Detail 403, dark", showBackground = true)
@Composable
private fun DetailForbiddenDarkPreview() = PreviewFrame(darkTheme = true) {
    CallDetailScreen(call = PreviewForbiddenCall, onBack = {})
}

@Preview(name = "Detail network failure", showBackground = true)
@Composable
private fun DetailFailurePreview() = PreviewFrame(darkTheme = false) {
    CallDetailScreen(call = PreviewNetworkFailureCall, onBack = {})
}

@Preview(name = "Detail gone", showBackground = true)
@Composable
private fun DetailGonePreview() = PreviewFrame(darkTheme = false) {
    CallDetailScreen(call = null, onBack = {})
}

@Composable
private fun PreviewFrame(darkTheme: Boolean, content: @Composable () -> Unit) {
    KamereonTheme(darkTheme = darkTheme, content = content)
}
