package dev.davwheat.kamereonbrowser.charge.impl.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.charge.impl.ChargeHistory
import dev.davwheat.kamereonbrowser.charge.impl.ChargeHistorySummary
import dev.davwheat.kamereonbrowser.charge.impl.R
import dev.davwheat.kamereonbrowser.charge.impl.startedAt
import dev.davwheat.kamereonbrowser.data.model.ChargeSession
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.ui.component.ProblemNote
import dev.davwheat.kamereonbrowser.ui.component.SectionLoading
import dev.davwheat.kamereonbrowser.ui.component.StatTile
import dev.davwheat.kamereonbrowser.ui.component.StatValue
import dev.davwheat.kamereonbrowser.ui.component.StateKind
import dev.davwheat.kamereonbrowser.ui.component.StateMessage
import dev.davwheat.kamereonbrowser.ui.component.UnsupportedTile
import dev.davwheat.kamereonbrowser.ui.component.groupedListItemColors
import dev.davwheat.kamereonbrowser.ui.format.durationText
import dev.davwheat.kamereonbrowser.ui.format.failureDetail
import dev.davwheat.kamereonbrowser.ui.format.formatDateTime
import dev.davwheat.kamereonbrowser.ui.format.formatDecimal
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import dev.davwheat.kamereonbrowser.ui.R as UiR

private val StatTileMinWidth = 144.dp
private val MonthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("LLLL yyyy")

internal fun LazyListScope.chargeHistory(
    history: Loadable<ChargeHistory>,
    itemModifier: Modifier,
    onRetry: () -> Unit,
    onCheckAgain: () -> Unit,
) {
    when (history) {
        Loadable.Idle, Loadable.Loading -> item(key = "history-loading") {
            SectionLoading(description = stringResource(R.string.charge_history_loading), modifier = itemModifier)
        }
        is Loadable.Ready -> historyContent(history.value, itemModifier)
        is Loadable.Empty -> item(key = "history-empty") { EmptyHistory(itemModifier) }
        is Loadable.Unsupported -> item(key = "history-unsupported") {
            UnsupportedTile(
                title = stringResource(R.string.charge_history_unsupported_title),
                body = stringResource(R.string.charge_history_unsupported_body),
                onCheckAgain = onCheckAgain,
                modifier = itemModifier,
            )
        }
        is Loadable.Failed -> {
            val stale = history.stale
            item(key = "history-failed") {
                if (stale == null) {
                    StateMessage(
                        kind = StateKind.Failed,
                        icon = painterResource(UiR.drawable.sym_error),
                        title = stringResource(R.string.charge_history_failed_title),
                        body = stringResource(R.string.charge_failed_body),
                        technicalDetail = failureDetail(history.error),
                        actionLabel = stringResource(R.string.charge_try_again),
                        onAction = onRetry,
                        modifier = itemModifier,
                    )
                } else {
                    ProblemNote(
                        label = stringResource(R.string.charge_update_failed),
                        error = history.error,
                        onRetry = onRetry,
                        modifier = itemModifier,
                    )
                }
            }
            if (stale != null) historyContent(stale, itemModifier)
        }
    }
}

private fun LazyListScope.historyContent(history: ChargeHistory, itemModifier: Modifier) {
    if (history.isEmpty) {
        item(key = "history-empty") { EmptyHistory(itemModifier) }
        return
    }
    item(key = "history-summary") { SummaryTiles(history.summary, itemModifier) }
    val newest = history.months.first().sessions.first()
    history.months.forEach { month ->
        item(key = "month-${month.month}", contentType = "month") {
            MonthLabel(month.month, itemModifier.padding(top = Space.md))
        }
        itemsIndexed(
            items = month.sessions,
            key = { index, session -> "session-${month.month}-$index-${session.startedAt}" },
            contentType = { _, _ -> "session" },
        ) { index, session ->
            SessionRow(
                session = session,
                index = index,
                count = month.sessions.size,
                emphasised = session === newest,
                modifier = itemModifier,
            )
        }
    }
}

@Composable
private fun EmptyHistory(modifier: Modifier) {
    StateMessage(
        kind = StateKind.Empty,
        icon = painterResource(UiR.drawable.sym_history),
        title = stringResource(R.string.charge_history_empty_title),
        body = stringResource(R.string.charge_history_empty_body),
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryTiles(summary: ChargeHistorySummary, modifier: Modifier) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
        maxItemsInEachRow = 3,
    ) {
        val tileModifier = Modifier.weight(1f).widthIn(min = StatTileMinWidth)
        StatTile(
            label = stringResource(R.string.charge_history_count),
            icon = painterResource(UiR.drawable.sym_ev_station),
            modifier = tileModifier,
        ) {
            StatValue(value = summary.chargesLast30Days.toString())
        }
        StatTile(
            label = stringResource(R.string.charge_history_energy),
            icon = painterResource(UiR.drawable.sym_bolt),
            modifier = tileModifier,
        ) {
            StatValue(
                value = formatDecimal(summary.energyLast30DaysKwh),
                unit = stringResource(R.string.charge_session_energy_unit),
            )
        }
        StatTile(
            label = stringResource(R.string.charge_history_typical),
            icon = painterResource(UiR.drawable.sym_timer),
            modifier = tileModifier,
        ) {
            StatValue(value = durationText(summary.typicalDurationMinutes))
        }
    }
}

@Composable
private fun MonthLabel(month: YearMonth?, modifier: Modifier) {
    Text(
        text = month?.format(MonthFormatter) ?: stringResource(R.string.charge_history_unknown_date),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = Space.xs, vertical = Space.xs),
    )
}

@Composable
private fun SessionRow(
    session: ChargeSession,
    index: Int,
    count: Int,
    emphasised: Boolean,
    modifier: Modifier,
) {
    val title = formatDateTime(session.startedAt) ?: stringResource(R.string.charge_history_unknown_date)
    val startLevel = session.startLevelPercent
    val endLevel = session.endLevelPercent
    val levels = if (startLevel != null && endLevel != null) {
        stringResource(R.string.charge_session_levels, startLevel, endLevel)
    } else {
        null
    }
    val duration = durationText(session.durationMinutes)
    val supporting = listOfNotNull(duration, levels).joinToString(" · ")
    val energy = formatDecimal(session.energyKwh)
    val energyColor = if (emphasised) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant

    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = groupedListItemColors(),
        modifier = modifier.padding(top = if (index == 0) 0.dp else Space.segmentGap),
        supportingContent = supporting.takeIf { it.isNotEmpty() }?.let { text -> @Composable { Text(text) } },
        trailingContent = energy?.let {
            @Composable {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(
                        text = it,
                        style = KamereonTheme.type.numeralSmall,
                        color = energyColor,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(
                        text = stringResource(R.string.charge_session_energy_unit),
                        style = KamereonTheme.type.unit,
                        color = energyColor,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
            }
        },
    ) {
        Text(
            text = title,
            style = if (emphasised) {
                MaterialTheme.typography.titleMediumEmphasized
            } else {
                MaterialTheme.typography.titleMedium
            },
        )
    }
}
