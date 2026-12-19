package dev.davwheat.kamereonbrowser.inspector.impl

import dev.davwheat.kamereonbrowser.data.model.ApiCall
import dev.davwheat.kamereonbrowser.inspector.impl.resources.Res
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_action_status
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_battery
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_charge_history
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_charge_limit
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_charge_mode
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_charge_schedule
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_climate
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_cmd_charge
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_cmd_climate
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_cmd_engine
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_cmd_horn
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_cmd_lock
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_cmd_other
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_cmd_refresh_battery
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_cmd_refresh_climate
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_cmd_refresh_location
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_cmd_wake
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_ev_settings
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_garage
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_location
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_lock_status
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_mileage
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_sign_in
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_token_refresh
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_trips
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_user
import dev.davwheat.kamereonbrowser.inspector.impl.resources.hint_vehicle_list
import dev.davwheat.kamereonbrowser.inspector.impl.resources.status_bad_request
import dev.davwheat.kamereonbrowser.inspector.impl.resources.status_client_error
import dev.davwheat.kamereonbrowser.inspector.impl.resources.status_forbidden
import dev.davwheat.kamereonbrowser.inspector.impl.resources.status_none
import dev.davwheat.kamereonbrowser.inspector.impl.resources.status_not_acceptable
import dev.davwheat.kamereonbrowser.inspector.impl.resources.status_not_found
import dev.davwheat.kamereonbrowser.inspector.impl.resources.status_ok
import dev.davwheat.kamereonbrowser.inspector.impl.resources.status_other
import dev.davwheat.kamereonbrowser.inspector.impl.resources.status_rate_limited
import dev.davwheat.kamereonbrowser.inspector.impl.resources.status_redirect
import dev.davwheat.kamereonbrowser.inspector.impl.resources.status_server_error
import dev.davwheat.kamereonbrowser.inspector.impl.resources.status_unauthorised
import org.jetbrains.compose.resources.StringResource

internal val ApiCall.isFailed: Boolean get() = failure != null || (status ?: 0) >= 400

internal val ApiCall.isCommand: Boolean get() = method.equals("POST", ignoreCase = true)

internal val ApiCall.path: String get() = maskedUrl.substringBefore('?')

internal enum class StatusClass { Success, Redirect, Failure }

internal val ApiCall.statusClass: StatusClass
    get() = when (status) {
        in 200..299 -> StatusClass.Success
        in 300..399 -> StatusClass.Redirect
        else -> StatusClass.Failure
    }

private class HintRule(val matches: (String) -> Boolean, val label: StringResource)

private fun pathContains(fragment: String, label: StringResource) = HintRule({ it.contains(fragment) }, label)

private fun pathEndsWith(suffix: String, label: StringResource) = HintRule({ it.endsWith(suffix) }, label)

private val hintRules = listOf(
    pathContains("/refresh-token", Res.string.hint_token_refresh),
    pathContains("/oauth2/", Res.string.hint_sign_in),
    pathContains("/actions/status", Res.string.hint_action_status),
    pathContains("/actions/refresh-battery-status", Res.string.hint_cmd_refresh_battery),
    pathContains("/actions/refresh-location", Res.string.hint_cmd_refresh_location),
    pathContains("/actions/refresh-hvac-status", Res.string.hint_cmd_refresh_climate),
    pathContains("/actions/wake-up-vehicle", Res.string.hint_cmd_wake),
    pathContains("/actions/hvac-start", Res.string.hint_cmd_climate),
    pathContains("/actions/charging-start", Res.string.hint_cmd_charge),
    pathContains("/actions/horn-lights", Res.string.hint_cmd_horn),
    pathContains("/actions/lock-unlock", Res.string.hint_cmd_lock),
    pathContains("/actions/engine-start", Res.string.hint_cmd_engine),
    pathContains("/actions/", Res.string.hint_cmd_other),
    pathContains("/battery-status", Res.string.hint_battery),
    pathContains("/hvac-status", Res.string.hint_climate),
    pathContains("/location", Res.string.hint_location),
    pathContains("/cockpit", Res.string.hint_mileage),
    pathContains("/minimum-charge-limit", Res.string.hint_charge_limit),
    pathContains("/charging-settings", Res.string.hint_charge_schedule),
    pathContains("/charge-mode", Res.string.hint_charge_mode),
    pathContains("/charge-history", Res.string.hint_charge_history),
    pathEndsWith("/charges", Res.string.hint_charge_history),
    pathContains("/ev/settings", Res.string.hint_ev_settings),
    pathContains("/trip-history", Res.string.hint_trips),
    pathContains("/lock-status", Res.string.hint_lock_status),
    pathContains("/users/current", Res.string.hint_user),
    pathContains("/users/garage", Res.string.hint_garage),
    pathEndsWith("/vehicle", Res.string.hint_vehicle_list),
    pathEndsWith("/cars", Res.string.hint_vehicle_list),
)

internal fun ApiCall.endpointHint(): StringResource? = hintRules.firstOrNull { it.matches(path) }?.label

internal fun statusMeaning(status: Int?): StringResource = when (status) {
    null -> Res.string.status_none
    in 200..299 -> Res.string.status_ok
    in 300..399 -> Res.string.status_redirect
    400 -> Res.string.status_bad_request
    401 -> Res.string.status_unauthorised
    403 -> Res.string.status_forbidden
    404 -> Res.string.status_not_found
    406 -> Res.string.status_not_acceptable
    429 -> Res.string.status_rate_limited
    in 400..499 -> Res.string.status_client_error
    in 500..599 -> Res.string.status_server_error
    else -> Res.string.status_other
}
