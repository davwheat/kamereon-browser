package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import dev.davwheat.kamereonbrowser.car.impl.resources.car_cars_failed_for
import dev.davwheat.kamereonbrowser.car.impl.resources.car_try_again
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.ui.haptics.LocalAppHaptics
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.Section
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleLocation
import dev.davwheat.kamereonbrowser.data.model.valueOrNull
import dev.davwheat.kamereonbrowser.ui.component.AppBarPullToRefreshBox
import dev.davwheat.kamereonbrowser.ui.format.rememberNow
import dev.davwheat.kamereonbrowser.ui.format.updatedText
import dev.davwheat.kamereonbrowser.ui.theme.Space
import kotlin.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import dev.davwheat.kamereonbrowser.car.impl.resources.Res
import dev.davwheat.kamereonbrowser.car.impl.resources.car_account_button
import dev.davwheat.kamereonbrowser.car.impl.resources.car_title_fallback
import dev.davwheat.kamereonbrowser.car.impl.resources.car_lights_confirmed
import dev.davwheat.kamereonbrowser.car.impl.resources.car_horn_confirmed
import dev.davwheat.kamereonbrowser.car.impl.resources.car_location_confirmed
import dev.davwheat.kamereonbrowser.car.impl.resources.car_location_no_maps
import dev.davwheat.kamereonbrowser.car.impl.resources.car_checking
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_person

private val SinglePaneMaxWidth = 640.dp
private val TwoPaneMaxWidth = 1040.dp
private val TwoPaneMinWidth = 600.dp
private val HeroMaxSize = 220.dp
private val HeroMinSize = 140.dp
private val TwoColumnMinEffectiveWidth = 300.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CarScreen(
    state: CarUiState,
    actions: CarActions,
    modifier: Modifier = Modifier,
    initialSheetOpen: Boolean = false,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollState = rememberScrollState()
    val snackbarHostState = remember { SnackbarHostState() }
    var sheetOpen by rememberSaveable { mutableStateOf(initialSheetOpen) }
    val now = rememberNow()
    val barRowHeightPx = with(LocalDensity.current) { TopAppBarDefaults.TopAppBarExpandedHeight.toPx() }
    val pullState = rememberPullToRefreshState()
    var artworkLayer by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var bannerRestBounds by remember { mutableStateOf<Rect?>(null) }
    var barBounds by remember { mutableStateOf<Rect?>(null) }
    val cars = state.vehicles
    val bannerVehicle = state.selectedVehicle.takeIf {
        cars !is Loadable.Idle && cars !is Loadable.Loading && !(cars is Loadable.Failed && cars.stale.isNullOrEmpty())
    }

    ResetOnCarSwitch(state.selectedVin, scrollState, scrollBehavior)
    ConfirmationSnackbar(state.confirmation, snackbarHostState, actions.onConfirmationShown)
    if (state.cars.isNotEmpty()) VehicleListErrorSnackbar(state.vehicleListErrors.keys, snackbarHostState, actions.onRetryCars)

    Box(modifier.onGloballyPositioned { artworkLayer = it }) {
    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.onGloballyPositioned { bar ->
                    val bounds = artworkLayer?.takeIf { it.isAttached }?.localBoundingBoxOf(bar, clipBounds = false)
                    val titleRow = bounds?.copy(top = bounds.bottom - barRowHeightPx)
                    if (titleRow != barBounds) barBounds = titleRow
                },
                title = {
                    if (bannerVehicle == null) {
                        Text(
                            text = stringResource(Res.string.car_title_fallback),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { sheetOpen = true }, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            painter = painterResource(UiRes.drawable.sym_person),
                            contentDescription = stringResource(Res.string.car_account_button),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding).fillMaxSize()
        when {
            cars is Loadable.Idle || cars is Loadable.Loading -> HeroLoadingPlaceholder(contentModifier)
            cars is Loadable.Failed && cars.stale.isNullOrEmpty() -> CarsFailed(cars.error, actions.onRetryCars, contentModifier)
            state.cars.isEmpty() -> NoCars(state.accountName, actions.onRetryCars, contentModifier)
            else -> CarContent(
                state = state,
                actions = actions,
                now = now,
                scrollState = scrollState,
                scrollBehavior = scrollBehavior,
                snackbarHostState = snackbarHostState,
                pullState = pullState,
                onBannerPlaced = { slot ->
                    val bounds = artworkLayer?.takeIf { it.isAttached }?.localBoundingBoxOf(slot, clipBounds = false)
                    val atRest = bounds?.translate(0f, scrollState.value.toFloat())
                    if (atRest != bannerRestBounds) bannerRestBounds = atRest
                },
                modifier = contentModifier,
            )
        }
    }
        val restBounds = bannerRestBounds
        val bar = barBounds
        if (bannerVehicle != null && restBounds != null && bar != null) {
            CarBannerArtwork(
                vehicle = bannerVehicle,
                restBounds = restBounds,
                barBounds = bar,
                scrollOffset = { scrollState.value.toFloat() },
            )
        }
        if (bar != null) {
            PullToRefreshDefaults.LoadingIndicator(
                state = pullState,
                isRefreshing = state.isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, bar.bottom.roundToInt()) },
            )
        }
    }

    if (sheetOpen) {
        CarsSheet(
            cars = state.cars,
            selectedVin = state.selectedVin,
            accounts = state.accountsUi,
            distanceUnit = state.distanceUnit,
            onDistanceUnitChange = actions.onDistanceUnitChange,
            onRename = actions.onRenameCar,
            onSelect = actions.onSelectVehicle,
            accountActions = actions.accountActions,
            onDismiss = { sheetOpen = false },
        )
    }
}

@Composable
private fun freshnessText(state: CarUiState, now: Instant): String? {
    val battery = state.snapshot.battery
    return when {
        state.selectedVehicle == null -> null
        state.isRefreshing || battery is Loadable.Loading -> stringResource(Res.string.car_checking)
        else -> {
            val updatedAt = battery.valueOrNull?.updatedAt ?: (battery as? Loadable.Ready)?.fetchedAt
            updatedAt?.let { updatedText(it, now) }
        }
    }
}

@Composable
private fun CarCaption(vehicle: Vehicle, freshness: String?) {
    val name = vehicle.displayName.takeIf { !it.equals(vehicle.modelName, ignoreCase = true) }
    Column(
        modifier = Modifier.padding(top = Space.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        if (name != null) {
            Text(
                text = name,
                style = MaterialTheme.typography.headlineMediumEmphasized.copy(
                    hyphens = Hyphens.Auto,
                    lineBreak = LineBreak.Heading,
                ),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (freshness != null) {
            Text(
                text = freshness,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ResetOnCarSwitch(vin: String?, scrollState: ScrollState, scrollBehavior: TopAppBarScrollBehavior) {
    var shownVin by rememberSaveable { mutableStateOf(vin) }
    LaunchedEffect(vin) {
        if (vin != shownVin) {
            shownVin = vin
            scrollState.scrollTo(0)
            scrollBehavior.state.heightOffset = 0f
            scrollBehavior.state.contentOffset = 0f
        }
    }
}

@Composable
private fun ConfirmationSnackbar(
    confirmation: CarConfirmation?,
    snackbarHostState: SnackbarHostState,
    onShown: () -> Unit,
) {
    val haptics = LocalAppHaptics.current
    val scope = rememberCoroutineScope()
    val message = confirmation?.let {
        stringResource(
            when (it) {
                CarConfirmation.LightsFlashed -> Res.string.car_lights_confirmed
                CarConfirmation.HornSounded -> Res.string.car_horn_confirmed
                CarConfirmation.PositionUpdated -> Res.string.car_location_confirmed
            },
        )
    }
    LaunchedEffect(confirmation) {
        if (message != null) {
            haptics.confirm()
            scope.launch { snackbarHostState.showSnackbar(message) }
            onShown()
        }
    }
}

// The other accounts' cars still show, so a full-screen failure would hide them; a snackbar names the account instead.
@Composable
private fun VehicleListErrorSnackbar(failed: Set<Brand>, snackbarHostState: SnackbarHostState, onRetry: () -> Unit) {
    val messages = failed.sortedBy { it.ordinal }.map { stringResource(Res.string.car_cars_failed_for, it.maker) }
    val retry = stringResource(Res.string.car_try_again)
    LaunchedEffect(failed) {
        messages.forEach { message ->
            val result = snackbarHostState.showSnackbar(message, actionLabel = retry, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) {
                onRetry()
                return@LaunchedEffect
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CarContent(
    state: CarUiState,
    actions: CarActions,
    now: Instant,
    scrollState: ScrollState,
    scrollBehavior: TopAppBarScrollBehavior,
    snackbarHostState: SnackbarHostState,
    pullState: PullToRefreshState,
    onBannerPlaced: (LayoutCoordinates) -> Unit,
    modifier: Modifier = Modifier,
) {
    val openMaps = rememberMapsLauncher(state.selectedVehicle?.displayName.orEmpty(), snackbarHostState)

    AppBarPullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = actions.onRefresh,
        scrollBehavior = scrollBehavior,
        modifier = modifier,
        state = pullState,
        indicator = {},
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val twoPane = maxWidth >= TwoPaneMinWidth && maxWidth > maxHeight
            val paneWidth = if (twoPane) minOf(maxWidth, TwoPaneMaxWidth) / 2 else minOf(maxWidth, SinglePaneMaxWidth)
            val heroSize = heroSize(paneWidth - Space.screenEdge * 2, maxHeight)
            val columns = if (paneWidth / LocalDensity.current.fontScale >= TwoColumnMinEffectiveWidth) 2 else 1
            val stackButtons = columns == 1

            val hero: @Composable (Modifier) -> Unit = { heroModifier ->
                Column(heroModifier, verticalArrangement = Arrangement.spacedBy(Space.xl)) {
                    state.selectedVehicle?.let { vehicle ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            CarBannerSlot(description = vehicle.displayName, onPlaced = onBannerPlaced)
                            CarCaption(vehicle, freshnessText(state, now))
                        }
                    }
                    BatteryHero(
                        battery = state.snapshot.battery,
                        heroSize = heroSize,
                        onRetry = { actions.onRetrySection(Section.BATTERY, false) },
                        onCheckAgain = { actions.onRetrySection(Section.BATTERY, true) },
                    )
                    OnwardActions(actions.onOpenCharge, actions.onOpenClimate, stacked = stackButtons)
                }
            }
            val groups: @Composable (Modifier) -> Unit = { groupsModifier ->
                Column(groupsModifier, verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
                    ReadingsSection(state.snapshot, state.distanceUnit, columns, actions.onOpenClimate)
                    LocationSection(
                        location = state.snapshot.location,
                        locate = state.locate,
                        now = now,
                        onOpenMaps = openMaps,
                        onAskForPosition = actions.onAskForPosition.takeIf { state.capabilities.supports(CommandKind.REFRESH_LOCATION) },
                        onRetry = { actions.onRetrySection(Section.LOCATION, false) },
                        onCheckAgain = { actions.onRetrySection(Section.LOCATION, true) },
                        onDismissLocate = { actions.onDismissCommand(CommandKind.REFRESH_LOCATION) },
                    )
                    val findTargets = state.capabilities.availableHornLightsTargets
                    if (findTargets.isNotEmpty()) {
                        FindCarSection(
                            targets = findTargets,
                            hornLights = state.hornLights,
                            target = state.hornLightsTarget,
                            onSend = actions.onSendHornLights,
                            onDismiss = { actions.onDismissCommand(CommandKind.HORN_LIGHTS) },
                            stacked = stackButtons,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (twoPane) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = TwoPaneMaxWidth)
                            .fillMaxWidth()
                            .padding(Space.screenEdge),
                        horizontalArrangement = Arrangement.spacedBy(Space.groupGap),
                    ) {
                        hero(Modifier.weight(1f))
                        groups(Modifier.weight(1f))
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .widthIn(max = SinglePaneMaxWidth)
                            .fillMaxWidth()
                            .padding(Space.screenEdge),
                        verticalArrangement = Arrangement.spacedBy(Space.groupGap),
                    ) {
                        hero(Modifier.fillMaxWidth())
                        groups(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

private fun heroSize(availableWidth: Dp, viewportHeight: Dp): Dp =
    minOf(HeroMaxSize, availableWidth * 0.8f, viewportHeight * 0.6f).coerceAtLeast(HeroMinSize)

@Composable
private fun rememberMapsLauncher(carName: String, snackbarHostState: SnackbarHostState): (VehicleLocation) -> Unit {
    val opener = rememberMapOpener()
    val scope = rememberCoroutineScope()
    val noMaps = stringResource(Res.string.car_location_no_maps)
    return remember(opener, carName, noMaps) {
        { location ->
            opener.open(location, carName) {
                scope.launch { snackbarHostState.showSnackbar(noMaps) }
            }
        }
    }
}
