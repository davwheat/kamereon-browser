package dev.davwheat.kamereonbrowser.shell

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.navigation.AddAccountRoute
import dev.davwheat.kamereonbrowser.shared.resources.sign_in_ended
import dev.davwheat.kamereonbrowser.shared.resources.sign_in_ended_action
import dev.zacsweers.metrox.viewmodel.metroViewModel
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import dev.davwheat.kamereonbrowser.navigation.CallDetailRoute
import dev.davwheat.kamereonbrowser.navigation.CarRoute
import dev.davwheat.kamereonbrowser.navigation.ChargeRoute
import dev.davwheat.kamereonbrowser.navigation.ClimateRoute
import dev.davwheat.kamereonbrowser.navigation.InspectRoute
import dev.davwheat.kamereonbrowser.navigation.NavigationState
import dev.davwheat.kamereonbrowser.navigation.TopLevelRoute
import dev.davwheat.kamereonbrowser.navigation.TopLevelRoutes
import dev.davwheat.kamereonbrowser.navigation.rememberNavigationState
import dev.davwheat.kamereonbrowser.shared.resources.Res
import dev.davwheat.kamereonbrowser.shared.resources.destination_car
import dev.davwheat.kamereonbrowser.shared.resources.destination_charge
import dev.davwheat.kamereonbrowser.shared.resources.destination_climate
import dev.davwheat.kamereonbrowser.shared.resources.destination_inspect
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_bolt
import dev.davwheat.kamereonbrowser.ui.resources.sym_bolt_fill1
import dev.davwheat.kamereonbrowser.ui.resources.sym_data_object
import dev.davwheat.kamereonbrowser.ui.resources.sym_data_object_fill1
import dev.davwheat.kamereonbrowser.ui.resources.sym_directions_car
import dev.davwheat.kamereonbrowser.ui.resources.sym_directions_car_fill1
import dev.davwheat.kamereonbrowser.ui.resources.sym_mode_fan
import dev.davwheat.kamereonbrowser.ui.resources.sym_mode_fan_fill1
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val RAIL_MIN_WIDTH = 600.dp

private data class Destination(
    val label: StringResource,
    val icon: DrawableResource,
    val selectedIcon: DrawableResource,
)

private fun TopLevelRoute.destination(): Destination = when (this) {
    CarRoute -> Destination(Res.string.destination_car, UiRes.drawable.sym_directions_car, UiRes.drawable.sym_directions_car_fill1)
    ChargeRoute -> Destination(Res.string.destination_charge, UiRes.drawable.sym_bolt, UiRes.drawable.sym_bolt_fill1)
    ClimateRoute -> Destination(Res.string.destination_climate, UiRes.drawable.sym_mode_fan, UiRes.drawable.sym_mode_fan_fill1)
    InspectRoute -> Destination(Res.string.destination_inspect, UiRes.drawable.sym_data_object, UiRes.drawable.sym_data_object_fill1)
}

@Composable
fun MainShell(features: Features, viewModel: AppViewModel = metroViewModel()) {
    val navigation = rememberNavigationState()
    val transitions = rememberNavigationTransitions()
    val snackbarHostState = remember { SnackbarHostState() }
    val endedSignIns by viewModel.endedSignIns.collectAsStateWithLifecycle()

    val entryProvider = entryProvider<NavKey> {
        entry<CarRoute> {
            features.car.Content(
                onOpenCharge = dropUnlessResumed { navigation.select(ChargeRoute) },
                onOpenClimate = dropUnlessResumed { navigation.select(ClimateRoute) },
                onAddAccount = dropUnlessResumed { navigation.push(AddAccountRoute()) },
            )
        }
        entry<ChargeRoute> { features.charge.Content() }
        entry<ClimateRoute> { features.climate.Content() }
        entry<InspectRoute> {
            features.inspector.Content(onOpenCall = { callId -> navigation.push(CallDetailRoute(callId)) })
        }
        entry<CallDetailRoute>(
            metadata = NavDisplay.transitionSpec { transitions.openDetail } +
                NavDisplay.popTransitionSpec { transitions.closeDetail } +
                NavDisplay.predictivePopTransitionSpec { transitions.closeDetail },
        ) { route ->
            features.inspector.CallDetail(callId = route.callId, onBack = dropUnlessResumed { navigation.goBack() })
        }
        entry<AddAccountRoute>(
            metadata = NavDisplay.transitionSpec { transitions.openDetail } +
                NavDisplay.popTransitionSpec { transitions.closeDetail } +
                NavDisplay.predictivePopTransitionSpec { transitions.closeDetail },
        ) { route ->
            features.signIn.AddAccount(
                brand = route.brand?.let { name -> Brand.entries.firstOrNull { it.name == name } },
                onBack = dropUnlessResumed { navigation.goBack() },
                onSignedIn = { navigation.goBack() },
            )
        }
    }
    val entries = navigation.toDecoratedEntries(entryProvider)

    // The sign-in flow takes the whole screen, like the first sign-in, so the destinations hide while it's open.
    val showsDestinations = navigation.currentRoute !is AddAccountRoute

    PinPromptHost()
    EndedSignInNotice(
        ended = endedSignIns.firstOrNull(),
        snackbarHostState = snackbarHostState,
        onSignIn = { brand -> navigation.push(AddAccountRoute(brand.name)) },
        onShown = viewModel::acknowledgeEndedSignIn,
    )
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wide = maxWidth >= RAIL_MIN_WIDTH
        Scaffold(
            contentWindowInsets = WindowInsets(0.dp),
            bottomBar = { if (!wide && showsDestinations) DestinationBar(navigation) },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            if (wide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (showsDestinations) DestinationRail(navigation)
                    Box(modifier = Modifier.weight(1f)) {
                        Destinations(entries, navigation, transitions)
                    }
                }
            } else {
                Destinations(
                    entries = entries,
                    navigation = navigation,
                    transitions = transitions,
                    modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
                )
            }
        }
    }
}

// The owner isn't sent back to the sign-in screen while other accounts remain, so this is how they learn of it.
@Composable
private fun EndedSignInNotice(
    ended: Brand?,
    snackbarHostState: SnackbarHostState,
    onSignIn: (Brand) -> Unit,
    onShown: (Brand) -> Unit,
) {
    if (ended == null) return
    val message = stringResource(Res.string.sign_in_ended, ended.maker)
    val action = stringResource(Res.string.sign_in_ended_action)
    val signIn by rememberUpdatedState(onSignIn)
    val shown by rememberUpdatedState(onShown)
    LaunchedEffect(ended) {
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = action,
            withDismissAction = true,
            duration = SnackbarDuration.Indefinite,
        )
        shown(ended)
        if (result == SnackbarResult.ActionPerformed) signIn(ended)
    }
}

@Composable
private fun Destinations(
    entries: List<NavEntry<NavKey>>,
    navigation: NavigationState,
    transitions: NavigationTransitions,
    modifier: Modifier = Modifier,
) {
    NavDisplay(
        entries = entries,
        modifier = modifier,
        onBack = { navigation.goBack() },
        transitionSpec = { transitions.betweenTabs },
        popTransitionSpec = { transitions.betweenTabs },
        predictivePopTransitionSpec = { transitions.betweenTabs },
    )
}

@Composable
private fun DestinationBar(navigation: NavigationState) {
    ShortNavigationBar {
        TopLevelRoutes.forEach { route ->
            val selected = route == navigation.topLevelRoute
            ShortNavigationBarItem(
                selected = selected,
                onClick = { navigation.select(route) },
                icon = { DestinationIcon(route, selected) },
                label = { Text(stringResource(route.destination().label)) },
            )
        }
    }
}

@Composable
private fun DestinationRail(navigation: NavigationState) {
    WideNavigationRail {
        TopLevelRoutes.forEach { route ->
            val selected = route == navigation.topLevelRoute
            WideNavigationRailItem(
                selected = selected,
                onClick = { navigation.select(route) },
                icon = { DestinationIcon(route, selected) },
                label = { Text(stringResource(route.destination().label)) },
                railExpanded = false,
            )
        }
    }
}

@Composable
private fun DestinationIcon(route: TopLevelRoute, selected: Boolean) {
    val destination = route.destination()
    Icon(
        painter = painterResource(if (selected) destination.selectedIcon else destination.icon),
        contentDescription = null,
    )
}
