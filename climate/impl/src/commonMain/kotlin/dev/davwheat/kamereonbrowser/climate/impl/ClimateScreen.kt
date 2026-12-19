package dev.davwheat.kamereonbrowser.climate.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.climate.impl.resources.Res
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_check_again
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_empty_body
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_empty_body_no_ask
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_empty_title
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_failed_body
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_failed_title
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_new_reading
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_started
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_stopped
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_subtitle_with_freshness
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_title
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_try_again
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_unsupported_body
import dev.davwheat.kamereonbrowser.climate.impl.resources.climate_unsupported_title
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.ui.component.AppBarPullToRefreshBox
import dev.davwheat.kamereonbrowser.ui.component.StateKind
import dev.davwheat.kamereonbrowser.ui.component.StateMessage
import dev.davwheat.kamereonbrowser.ui.format.failureDetail
import dev.davwheat.kamereonbrowser.ui.format.updatedText
import dev.davwheat.kamereonbrowser.ui.haptics.LocalAppHaptics
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_block
import dev.davwheat.kamereonbrowser.ui.resources.sym_cloud_off
import dev.davwheat.kamereonbrowser.ui.resources.sym_hourglass_empty
import dev.davwheat.kamereonbrowser.ui.theme.Space
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val HERO_MAX = 240.dp
private val SINGLE_PANE_MAX = 640.dp
private val TWO_PANE_MAX = 1040.dp
private val TWO_PANE_MIN_WIDTH = 560.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ClimateScreen(
    state: ClimateUiState,
    actions: ClimateActions,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalAppHaptics.current
    val scope = rememberCoroutineScope()
    val messageText = state.message?.let { stringResource(it.text()) }
    LaunchedEffect(messageText) {
        if (messageText != null) {
            haptics.confirm()
            scope.launch { snackbarHostState.showSnackbar(messageText) }
            actions.onMessageShown()
        }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val subtitle = subtitle(state)

    Scaffold(
        modifier = modifier,
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text(stringResource(Res.string.climate_title)) },
                subtitle = subtitle?.let { text -> { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        AppBarPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = actions.onRefresh,
            scrollBehavior = scrollBehavior,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
        ) {
            ClimateBody(state, actions)
        }
    }
}

@Composable
private fun ClimateBody(state: ClimateUiState, actions: ClimateActions) {
    val climate = state.climate
    when {
        climate is Loadable.Unsupported -> FullScreenMessage {
            StateMessage(
                kind = StateKind.Unsupported,
                icon = painterResource(UiRes.drawable.sym_block),
                title = stringResource(Res.string.climate_unsupported_title),
                body = stringResource(Res.string.climate_unsupported_body),
                actionLabel = stringResource(Res.string.climate_check_again),
                onAction = actions.onCheckAgain,
            )
        }
        climate is Loadable.Failed && climate.stale == null -> FullScreenMessage {
            StateMessage(
                kind = StateKind.Failed,
                icon = painterResource(UiRes.drawable.sym_cloud_off),
                title = stringResource(Res.string.climate_failed_title),
                body = stringResource(Res.string.climate_failed_body),
                technicalDetail = failureDetail(climate.error),
                actionLabel = stringResource(Res.string.climate_try_again),
                onAction = actions.onRefresh,
            )
        }
        else -> BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = maxWidth
            val height = maxHeight
            if (width > height && width >= TWO_PANE_MIN_WIDTH) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .widthIn(max = TWO_PANE_MAX)
                        .fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(Space.groupGap),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(start = Space.screenEdge, top = Space.lg, bottom = Space.lg),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        HeroSlot(state, size = minOf(HERO_MAX, height * 0.6f))
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(end = Space.screenEdge, top = Space.lg, bottom = Space.lg),
                        verticalArrangement = Arrangement.spacedBy(Space.groupGap),
                    ) {
                        Controls(state, actions)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Space.screenEdge, vertical = Space.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = SINGLE_PANE_MAX).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Space.groupGap),
                    ) {
                        HeroSlot(state, size = minOf(HERO_MAX, (width - Space.screenEdge * 2) * 0.75f))
                        Controls(state, actions)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroSlot(state: ClimateUiState, size: Dp) {
    val status = state.status
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        when {
            status != null -> {
                ClimateHero(status = status, size = size)
                ClimateChips(climate = state.climate, status = status)
            }
            state.climate is Loadable.Empty -> StateMessage(
                kind = StateKind.Empty,
                icon = painterResource(UiRes.drawable.sym_hourglass_empty),
                title = stringResource(Res.string.climate_empty_title),
                body = stringResource(if (state.canAskCar) Res.string.climate_empty_body else Res.string.climate_empty_body_no_ask),
            )
            else -> HeroLoading(size = size)
        }
    }
}

@Composable
private fun Controls(state: ClimateUiState, actions: ClimateActions) {
    if (state.canStart) {
        TemperaturePicker(
            celsius = state.targetTemperatureC,
            range = state.temperatureRange,
            climateOn = state.isOn,
            onChange = actions.onTargetChange,
        )
    }
    ClimateMainAction(
        state = state,
        enabled = state.status != null || state.climate is Loadable.Empty,
        onStart = actions.onStart,
        onStop = actions.onStop,
        onDismissCommand = actions.onDismissCommand,
    )
    if (state.canAskCar) {
        OutOfDateGroup(state = state, onAskCar = actions.onAskCar, onDismissCommand = actions.onDismissCommand)
    }
}

@Composable
private fun FullScreenMessage(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.screenEdge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(Modifier.widthIn(max = SINGLE_PANE_MAX)) { content() }
    }
}

@Composable
private fun subtitle(state: ClimateUiState): String? {
    val carName = state.carName ?: return null
    val updatedAt = state.status?.updatedAt ?: return carName
    return stringResource(Res.string.climate_subtitle_with_freshness, carName, updatedText(updatedAt))
}

private fun ClimateMessage.text(): StringResource = when (this) {
    ClimateMessage.Started -> Res.string.climate_started
    ClimateMessage.Stopped -> Res.string.climate_stopped
    ClimateMessage.NewReading -> Res.string.climate_new_reading
}
