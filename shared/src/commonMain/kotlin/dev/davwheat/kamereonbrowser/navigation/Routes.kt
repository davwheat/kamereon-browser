package dev.davwheat.kamereonbrowser.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface TopLevelRoute : NavKey

@Serializable
data object CarRoute : TopLevelRoute

@Serializable
data object ChargeRoute : TopLevelRoute

@Serializable
data object ClimateRoute : TopLevelRoute

@Serializable
data object InspectRoute : TopLevelRoute

@Serializable
data class CallDetailRoute(val callId: Long) : NavKey

/** The sign-in flow for one more maker. [brand] is a `Brand` name to start at that maker's form. */
@Serializable
data class AddAccountRoute(val brand: String? = null) : NavKey

val TopLevelRoutes: List<TopLevelRoute> = listOf(CarRoute, ChargeRoute, ClimateRoute, InspectRoute)
