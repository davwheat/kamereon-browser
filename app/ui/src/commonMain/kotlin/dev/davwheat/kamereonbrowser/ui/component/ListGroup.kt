package dev.davwheat.kamereonbrowser.ui.component

import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/**
 * Colours for a `SegmentedListItem` in a group: each row sits on `surfaceContainerHigh`, and a selected row on
 * `secondaryContainer`. Pair with `ListItemDefaults.segmentedShapes(index, count)` and `Space.segmentGap`.
 */
@Composable
fun groupedListItemColors(): ListItemColors {
    val scheme = MaterialTheme.colorScheme
    return ListItemDefaults.segmentedColors(
        containerColor = scheme.surfaceContainerHigh,
        disabledContainerColor = scheme.surfaceContainerHigh,
        selectedContainerColor = scheme.secondaryContainer,
    )
}
