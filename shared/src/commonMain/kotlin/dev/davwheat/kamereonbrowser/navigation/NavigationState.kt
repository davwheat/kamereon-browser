package dev.davwheat.kamereonbrowser.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

// Outside the JVM there's no reflection, so each route has to be registered to be saved and restored.
private val BackStackConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(CarRoute::class)
            subclass(ChargeRoute::class)
            subclass(ClimateRoute::class)
            subclass(InspectRoute::class)
            subclass(CallDetailRoute::class)
            subclass(AddAccountRoute::class)
        }
    }
}

@Composable
fun rememberNavigationState(): NavigationState {
    val selectedIndex = rememberSaveable { mutableIntStateOf(0) }
    val backStacks = TopLevelRoutes.associateWith { route -> rememberNavBackStack(BackStackConfiguration, route) }
    return remember { NavigationState(selectedIndex, backStacks) }
}

/**
 * One back stack per top-level route. The start route always sits under the selected one, so that Back from any
 * other tab previews, and then returns to, the Car screen before it leaves the app.
 */
class NavigationState(
    private val selectedIndex: MutableIntState,
    private val backStacks: Map<TopLevelRoute, NavBackStack<NavKey>>,
) {
    val startRoute: TopLevelRoute = TopLevelRoutes.first()

    var topLevelRoute: TopLevelRoute
        get() = TopLevelRoutes[selectedIndex.intValue]
        private set(value) {
            selectedIndex.intValue = TopLevelRoutes.indexOf(value)
        }

    val canGoBack: Boolean
        get() = topLevelRoute != startRoute || currentStack.size > 1

    val currentRoute: NavKey
        get() = currentStack.last()

    private val currentStack: NavBackStack<NavKey>
        get() = backStacks.getValue(topLevelRoute)

    fun select(route: TopLevelRoute) {
        if (route == topLevelRoute) {
            popToRoot()
        } else {
            topLevelRoute = route
        }
    }

    fun push(route: NavKey) {
        currentStack.add(route)
    }

    fun goBack() {
        if (currentStack.size > 1) {
            currentStack.removeLastOrNull()
        } else {
            topLevelRoute = startRoute
        }
    }

    private fun popToRoot() {
        while (currentStack.size > 1) currentStack.removeLastOrNull()
    }

    @Composable
    fun toDecoratedEntries(entryProvider: (NavKey) -> NavEntry<NavKey>): List<NavEntry<NavKey>> {
        val decorated = backStacks.mapValues { (_, stack) ->
            rememberDecoratedNavEntries(
                backStack = stack,
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                entryProvider = entryProvider,
            )
        }
        val routesInUse = if (topLevelRoute == startRoute) listOf(startRoute) else listOf(startRoute, topLevelRoute)
        return routesInUse.flatMap { decorated.getValue(it) }
    }
}
