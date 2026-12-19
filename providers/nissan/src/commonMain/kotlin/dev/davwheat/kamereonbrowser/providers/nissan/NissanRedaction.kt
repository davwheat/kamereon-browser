package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.providers.api.IdentifierPath
import dev.davwheat.kamereonbrowser.providers.api.RedactionRules

internal val NissanRedaction = RedactionRules(
    secretKeys = setOf("customerid", "uuid", "mobilenumber", "registrationnumber", "sessiondatakey", "idpid"),
    secretQueryParameters = setOf("sessiondatakey"),
    // The Kamereon services put the user ID in the path: /users/{userId}. `current` and `garage` are fixed names.
    identifierPaths = listOf(IdentifierPath("users") { it !in setOf("current", "garage") }),
)
