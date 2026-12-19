package dev.davwheat.kamereonbrowser.shell

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import dev.davwheat.kamereonbrowser.R
import dev.davwheat.kamereonbrowser.navigation.CallDetailRoute
import dev.davwheat.kamereonbrowser.navigation.CarRoute
import dev.davwheat.kamereonbrowser.navigation.ChargeRoute
import dev.davwheat.kamereonbrowser.navigation.ClimateRoute
import dev.davwheat.kamereonbrowser.navigation.InspectRoute
import dev.davwheat.kamereonbrowser.navigation.NavigationState
import dev.davwheat.kamereonbrowser.navigation.TopLevelRoute
import dev.davwheat.kamereonbrowser.navigation.TopLevelRoutes
import dev.davwheat.kamereonbrowser.navigation.rememberNavigationState
import dev.davwheat.kamereonbrowser.ui.R as UiR

private val RAIL_MIN_WIDTH = 600.dp

private data class Destination(
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val selectedIcon: Int,
)

private fun TopLevelRoute.destination(): Destination = when (this) {
    CarRoute -> Destination(R.string.destination_car, UiR.drawable.sym_directions_car, UiR.drawable.sym_directions_car_fill1)
    ChargeRoute -> Destination(R.string.destination_charge, UiR.drawable.sym_bolt, UiR.drawable.sym_bolt_fill1)
    ClimateRoute -> Destination(R.string.destination_climate, UiR.drawable.sym_mode_fan, UiR.drawable.sym_mode_fan_fill1)
    InspectRoute -> Destination(R.string.destination_inspect, UiR.drawable.sym_data_object, UiR.drawable.sym_data_object_fill1)
}

@Composable
fun MainShell(features: Features) {
    val navigation = rememberNavigationState()
    val transitions = rememberNavigationTransitions()

    val entryProvider = entryProvider<NavKey> {
        entry<CarRoute> {
            features.car.Content(
                onOpenCharge = dropUnlessResumed { navigation.select(ChargeRoute) },
                onOpenClimate = dropUnlessResumed { navigation.select(ClimateRoute) },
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
    }
    val entries = navigation.toDecoratedEntries(entryProvider)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth >= RAIL_MIN_WIDTH) {
            Row(modifier = Modifier.fillMaxSize()) {
                DestinationRail(navigation)
                Box(modifier = Modifier.weight(1f)) {
                    Destinations(entries, navigation, transitions)
                }
            }
        } else {
            Scaffold(
                contentWindowInsets = WindowInsets(0.dp),
                bottomBar = { DestinationBar(navigation) },
            ) { innerPadding ->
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
