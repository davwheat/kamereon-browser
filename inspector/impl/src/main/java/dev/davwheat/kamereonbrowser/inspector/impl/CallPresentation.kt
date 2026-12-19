package dev.davwheat.kamereonbrowser.inspector.impl

import androidx.annotation.StringRes
import dev.davwheat.kamereonbrowser.data.model.ApiCall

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

private class HintRule(val matches: (String) -> Boolean, @StringRes val label: Int)

private fun pathContains(fragment: String, @StringRes label: Int) = HintRule({ it.contains(fragment) }, label)

private fun pathEndsWith(suffix: String, @StringRes label: Int) = HintRule({ it.endsWith(suffix) }, label)

private val hintRules = listOf(
    pathContains("/refresh-token", R.string.hint_token_refresh),
    pathContains("/oauth2/", R.string.hint_sign_in),
    pathContains("/actions/status", R.string.hint_action_status),
    pathContains("/actions/refresh-battery-status", R.string.hint_cmd_refresh_battery),
    pathContains("/actions/refresh-location", R.string.hint_cmd_refresh_location),
    pathContains("/actions/refresh-hvac-status", R.string.hint_cmd_refresh_climate),
    pathContains("/actions/wake-up-vehicle", R.string.hint_cmd_wake),
    pathContains("/actions/hvac-start", R.string.hint_cmd_climate),
    pathContains("/actions/charging-start", R.string.hint_cmd_charge),
    pathContains("/actions/horn-lights", R.string.hint_cmd_horn),
    pathContains("/actions/lock-unlock", R.string.hint_cmd_lock),
    pathContains("/actions/engine-start", R.string.hint_cmd_engine),
    pathContains("/actions/", R.string.hint_cmd_other),
    pathContains("/battery-status", R.string.hint_battery),
    pathContains("/hvac-status", R.string.hint_climate),
    pathContains("/location", R.string.hint_location),
    pathContains("/cockpit", R.string.hint_mileage),
    pathContains("/minimum-charge-limit", R.string.hint_charge_limit),
    pathContains("/charging-settings", R.string.hint_charge_schedule),
    pathContains("/charge-mode", R.string.hint_charge_mode),
    pathContains("/charge-history", R.string.hint_charge_history),
    pathEndsWith("/charges", R.string.hint_charge_history),
    pathContains("/ev/settings", R.string.hint_ev_settings),
    pathContains("/trip-history", R.string.hint_trips),
    pathContains("/lock-status", R.string.hint_lock_status),
    pathContains("/users/current", R.string.hint_user),
    pathContains("/users/garage", R.string.hint_garage),
    pathEndsWith("/vehicle", R.string.hint_vehicle_list),
    pathEndsWith("/cars", R.string.hint_vehicle_list),
)

@StringRes
internal fun ApiCall.endpointHint(): Int? = hintRules.firstOrNull { it.matches(path) }?.label

@StringRes
internal fun statusMeaning(status: Int?): Int = when (status) {
    null -> R.string.status_none
    in 200..299 -> R.string.status_ok
    in 300..399 -> R.string.status_redirect
    400 -> R.string.status_bad_request
    401 -> R.string.status_unauthorised
    403 -> R.string.status_forbidden
    404 -> R.string.status_not_found
    406 -> R.string.status_not_acceptable
    429 -> R.string.status_rate_limited
    in 400..499 -> R.string.status_client_error
    in 500..599 -> R.string.status_server_error
    else -> R.string.status_other
}
