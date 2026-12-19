package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.providers.api.IdentifierPath
import dev.davwheat.kamereonbrowser.providers.api.RedactionRules

private val UUID = Regex("[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}")

internal val HyundaiRedaction = RedactionRules(
    secretKeys = setOf(
        "nonccstoken", "nonccsrefreshtoken", "exchangeableaccesstoken", "exchangeablerefreshtoken", "ccsaccesstoken",
        "controltoken", "deviceid", "vehicleid", "stamp", "fingerprint", "x-fingerprint", "encryptedpassword", "regid",
    ),
    // The vehicle API names the car by a UUID: /vehicles/{vehicleId}, /notifications/{vehicleId}/records.
    identifierPaths = listOf(
        IdentifierPath("vehicles") { UUID.matches(it) },
        IdentifierPath("notifications") { UUID.matches(it) },
    ),
)
