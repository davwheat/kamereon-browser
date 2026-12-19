package dev.davwheat.kamereonbrowser.charge.impl.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davwheat.kamereonbrowser.charge.impl.ChargeConfirmation
import dev.davwheat.kamereonbrowser.charge.impl.ChargeUiState
import dev.davwheat.kamereonbrowser.charge.impl.ChargeViewModel
import dev.davwheat.kamereonbrowser.charge.impl.resources.Res
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_battery_empty_body
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_battery_empty_title
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_battery_failed_title
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_battery_unsupported_title
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_failed_body
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_hero_loading
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_history_title
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limit_set_result
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_limits_set_result
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_started
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_stopped
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_subtitle
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_title
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_try_again
import dev.davwheat.kamereonbrowser.charge.impl.resources.charge_update_failed
import dev.davwheat.kamereonbrowser.data.model.BatteryStatus
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.Section
import dev.davwheat.kamereonbrowser.ui.component.AppBarPullToRefreshBox
import dev.davwheat.kamereonbrowser.ui.component.ProblemNote
import dev.davwheat.kamereonbrowser.ui.component.SectionHeader
import dev.davwheat.kamereonbrowser.ui.component.SectionLoading
import dev.davwheat.kamereonbrowser.ui.component.StateKind
import dev.davwheat.kamereonbrowser.ui.component.StateMessage
import dev.davwheat.kamereonbrowser.ui.component.UnsupportedTile
import dev.davwheat.kamereonbrowser.ui.format.failureDetail
import dev.davwheat.kamereonbrowser.ui.format.updatedText
import dev.davwheat.kamereonbrowser.ui.haptics.LocalAppHaptics
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_battery_full
import dev.davwheat.kamereonbrowser.ui.resources.sym_error
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val MaxContentWidth = 640.dp

internal class ChargeActions(
    val onRefresh: () -> Unit = {},
    val onRetry: (Section) -> Unit = {},
    val onStartCharging: () -> Unit = {},
    val onStopCharging: () -> Unit = {},
    val onSetChargeLimit: (Int, Int?) -> Unit = { _, _ -> },
    val onAssumedChargeLimitChange: (Int) -> Unit = {},
    val onConfirmationShown: () -> Unit = {},
    val onDismissCommand: (CommandKind) -> Unit = {},
)

@Composable
internal fun ChargeRoute(viewModel: ChargeViewModel = metroViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions = remember(viewModel) {
        ChargeActions(
            onRefresh = viewModel::refresh,
            onRetry = viewModel::retry,
            onStartCharging = viewModel::startCharging,
            onStopCharging = viewModel::stopCharging,
            onSetChargeLimit = viewModel::setChargeLimit,
            onAssumedChargeLimitChange = viewModel::setAssumedChargeLimit,
            onConfirmationShown = viewModel::onConfirmationShown,
            onDismissCommand = viewModel::dismissCommand,
        )
    }
    ChargeScreen(state = state, actions = actions)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ChargeScreen(state: ChargeUiState, actions: ChargeActions, modifier: Modifier = Modifier) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalAppHaptics.current
    val scope = rememberCoroutineScope()
    val confirmationMessage = state.confirmation?.let { confirmationText(it) }
    val subtitleText = subtitle(state)

    LaunchedEffect(state.confirmation) {
        if (confirmationMessage != null) {
            haptics.confirm()
            scope.launch { snackbarHostState.showSnackbar(confirmationMessage) }
            actions.onConfirmationShown()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text(stringResource(Res.string.charge_title)) },
                subtitle = subtitleText?.let { text -> @Composable { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        AppBarPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = actions.onRefresh,
            scrollBehavior = scrollBehavior,
            modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding()),
        ) {
            ChargeContent(state = state, actions = actions, innerPadding = innerPadding)
        }
    }
}

@Composable
private fun ChargeContent(state: ChargeUiState, actions: ChargeActions, innerPadding: PaddingValues) {
    val direction = LocalLayoutDirection.current
    val itemModifier = Modifier.widthIn(max = MaxContentWidth).fillMaxWidth()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
        contentPadding = PaddingValues(
            start = innerPadding.calculateStartPadding(direction) + Space.screenEdge,
            end = innerPadding.calculateEndPadding(direction) + Space.screenEdge,
            top = Space.sm,
            bottom = innerPadding.calculateBottomPadding() + Space.groupGap,
        ),
    ) {
        battery(state, actions, itemModifier)
        item(key = "limit", contentType = "limit") {
            ChargeLimitGroup(
                limit = state.chargeLimit,
                assumedLimit = state.assumedChargeLimit,
                canSetLimit = state.canSetLimit,
                options = state.capabilities.chargeLimits,
                progress = state.progressOf(CommandKind.SET_CHARGE_LIMIT),
                busy = state.isBusy(CommandKind.SET_CHARGE_LIMIT),
                onSetLimit = actions.onSetChargeLimit,
                onAssumedLimitChange = actions.onAssumedChargeLimitChange,
                onRetry = { actions.onRetry(Section.CHARGE_LIMIT) },
                onDismissCommand = { actions.onDismissCommand(CommandKind.SET_CHARGE_LIMIT) },
                modifier = itemModifier.padding(top = Space.groupGap),
            )
        }
        item(key = "history-header", contentType = "header") {
            SectionHeader(
                title = stringResource(Res.string.charge_history_title),
                modifier = itemModifier.padding(top = Space.groupGap, bottom = Space.md),
            )
        }
        chargeHistory(
            history = state.history,
            itemModifier = itemModifier,
            onRetry = { actions.onRetry(Section.CHARGES) },
            onCheckAgain = { actions.onRetry(Section.CHARGES) },
        )
    }
}

private fun LazyListScope.battery(state: ChargeUiState, actions: ChargeActions, itemModifier: Modifier) {
    when (val battery = state.battery) {
        Loadable.Idle, Loadable.Loading -> item(key = "hero", contentType = "hero") {
            HeroPanel(charging = false, modifier = itemModifier) {
                SectionLoading(description = stringResource(Res.string.charge_hero_loading))
            }
        }
        is Loadable.Ready -> heroWithAction(battery.value, state, actions, itemModifier)
        is Loadable.Failed -> {
            val stale = battery.stale
            if (stale != null) {
                heroWithAction(stale, state, actions, itemModifier)
                item(key = "battery-problem") {
                    ProblemNote(
                        label = stringResource(Res.string.charge_update_failed),
                        error = battery.error,
                        onRetry = { actions.onRetry(Section.BATTERY) },
                        modifier = itemModifier.padding(top = Space.md),
                    )
                }
            } else {
                item(key = "hero", contentType = "state") {
                    StateMessage(
                        kind = StateKind.Failed,
                        icon = painterResource(UiRes.drawable.sym_error),
                        title = stringResource(Res.string.charge_battery_failed_title),
                        body = stringResource(Res.string.charge_failed_body),
                        technicalDetail = failureDetail(battery.error),
                        actionLabel = stringResource(Res.string.charge_try_again),
                        onAction = { actions.onRetry(Section.BATTERY) },
                        modifier = itemModifier,
                    )
                }
            }
        }
        is Loadable.Empty -> item(key = "hero", contentType = "state") {
            StateMessage(
                kind = StateKind.Empty,
                icon = painterResource(UiRes.drawable.sym_battery_full),
                title = stringResource(Res.string.charge_battery_empty_title),
                body = stringResource(Res.string.charge_battery_empty_body),
                modifier = itemModifier,
            )
        }
        is Loadable.Unsupported -> item(key = "hero", contentType = "state") {
            UnsupportedTile(
                title = stringResource(Res.string.charge_battery_unsupported_title),
                onCheckAgain = { actions.onRetry(Section.BATTERY) },
                modifier = itemModifier,
            )
        }
    }
}

private fun LazyListScope.heroWithAction(
    status: BatteryStatus,
    state: ChargeUiState,
    actions: ChargeActions,
    itemModifier: Modifier,
) {
    item(key = "hero", contentType = "hero") {
        ChargeHero(
            status = status,
            limit = state.effectiveLimit,
            power = state.power,
            modifier = itemModifier,
        )
    }
    item(key = "action", contentType = "action") {
        ChargeAction(
            status = status,
            state = state,
            onStart = actions.onStartCharging,
            onStop = actions.onStopCharging,
            onDismissCommand = actions.onDismissCommand,
            modifier = itemModifier.padding(top = Space.lg),
        )
    }
}

@Composable
private fun subtitle(state: ChargeUiState): String? {
    val updated = state.updatedAt?.let { updatedText(it) }
    val name = state.vehicleName
    return when {
        name != null && updated != null -> stringResource(Res.string.charge_subtitle, name, updated)
        else -> name ?: updated
    }
}

@Composable
private fun confirmationText(confirmation: ChargeConfirmation): String = when (confirmation) {
    ChargeConfirmation.Started -> stringResource(Res.string.charge_started)
    ChargeConfirmation.Stopped -> stringResource(Res.string.charge_stopped)
    is ChargeConfirmation.LimitSet -> confirmation.fastPercent?.let {
        stringResource(Res.string.charge_limits_set_result, confirmation.percent, it)
    } ?: stringResource(Res.string.charge_limit_set_result, confirmation.percent)
}
