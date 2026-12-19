package dev.davwheat.kamereonbrowser.inspector.impl.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.inspector.impl.InspectorUiState
import dev.davwheat.kamereonbrowser.inspector.impl.resources.Res
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_call_count
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_cancel
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_clear
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_clear_dialog_body
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_clear_dialog_title
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_empty_body
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_empty_title
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_failed_count
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_filter_empty
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_intro
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_no_calls_subtitle
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_show_all
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_subtitle_join
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_title
import dev.davwheat.kamereonbrowser.ui.component.ShapeBadge
import dev.davwheat.kamereonbrowser.ui.format.rememberNow
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_data_object
import dev.davwheat.kamereonbrowser.ui.resources.sym_delete
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.davwheat.kamereonbrowser.ui.theme.StateShapes
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val ContentMaxWidth = 640.dp

@Composable
internal fun LogScreen(
    state: InspectorUiState,
    filter: CallFilter,
    onFilterChange: (CallFilter) -> Unit,
    onOpenCall: (callId: Long) -> Unit,
    onClear: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var confirmingClear by rememberSaveable { mutableStateOf(false) }
    val visibleCalls = filter.apply(state.calls)
    val itemSpatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val itemFadeSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val now = rememberNow()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text(stringResource(Res.string.inspector_title)) },
                subtitle = { Text(subtitle(state)) },
                actions = {
                    TextButton(onClick = { confirmingClear = true }, enabled = state.calls.isNotEmpty()) {
                        Icon(
                            painter = painterResource(UiRes.drawable.sym_delete),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.size(Space.sm))
                        Text(stringResource(Res.string.inspector_clear))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Space.screenEdge,
                    end = Space.screenEdge,
                    top = innerPadding.calculateTopPadding() + Space.sm,
                    bottom = innerPadding.calculateBottomPadding() + Space.groupGap,
                ),
                verticalArrangement = Arrangement.spacedBy(Space.segmentGap),
            ) {
                item(key = "intro") {
                    Text(
                        text = stringResource(Res.string.inspector_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.calls.isNotEmpty()) {
                    item(key = "filter") {
                        FilterRow(
                            selected = filter,
                            onSelect = onFilterChange,
                            modifier = Modifier.padding(vertical = Space.md),
                        )
                    }
                }
                when {
                    state.calls.isEmpty() -> item(key = "empty") { EmptyLog() }
                    visibleCalls.isEmpty() -> item(key = "filter-empty") {
                        FilterEmpty(onShowAll = { onFilterChange(CallFilter.All) })
                    }
                    else -> itemsIndexed(visibleCalls, key = { _, call -> call.id }) { index, call ->
                        CallRow(
                            call = call,
                            shapes = ListItemDefaults.segmentedShapes(index = index, count = visibleCalls.size),
                            now = now,
                            onClick = { onOpenCall(call.id) },
                            modifier = Modifier.animateItem(
                                fadeInSpec = itemFadeSpec,
                                placementSpec = itemSpatialSpec,
                                fadeOutSpec = itemFadeSpec,
                            ),
                        )
                    }
                }
            }
        }
    }

    if (confirmingClear) {
        AlertDialog(
            onDismissRequest = { confirmingClear = false },
            title = { Text(stringResource(Res.string.inspector_clear_dialog_title)) },
            text = { Text(stringResource(Res.string.inspector_clear_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingClear = false
                        onClear()
                    },
                ) { Text(stringResource(Res.string.inspector_clear)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingClear = false }) {
                    Text(stringResource(Res.string.inspector_cancel))
                }
            },
        )
    }
}

@Composable
private fun subtitle(state: InspectorUiState): String {
    if (state.calls.isEmpty()) return stringResource(Res.string.inspector_no_calls_subtitle)
    val count = pluralStringResource(Res.plurals.inspector_call_count, state.calls.size, state.calls.size)
    val failed = state.failedCount
    return if (failed == 0) {
        count
    } else {
        stringResource(Res.string.inspector_subtitle_join, count, stringResource(Res.string.inspector_failed_count, failed))
    }
}

@Composable
private fun EmptyLog() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        ShapeBadge(
            polygon = StateShapes.Inspector,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(88.dp),
        ) {
            Icon(
                painter = painterResource(UiRes.drawable.sym_data_object),
                contentDescription = null,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(Space.sm))
        Text(
            text = stringResource(Res.string.inspector_empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(Res.string.inspector_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun FilterEmpty(onShowAll: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.inspector_filter_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onShowAll) { Text(stringResource(Res.string.inspector_show_all)) }
    }
}
