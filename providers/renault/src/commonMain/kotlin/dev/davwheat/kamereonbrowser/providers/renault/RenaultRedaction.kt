package dev.davwheat.kamereonbrowser.providers.renault

import dev.davwheat.kamereonbrowser.providers.api.IdentifierPath
import dev.davwheat.kamereonbrowser.providers.api.RedactionRules

internal val RenaultRedaction = RedactionRules(
    secretKeys = setOf(
        "cookievalue", "sessiontoken", "sessionsecret", "regtoken", "gigyaassertion", "phvtoken", "providerassertion",
        "login_token", "logintoken", "personid", "accountid", "uid", "uidsignature", "gmid", "ucid", "loginid",
        "radiocode", "phonevalue",
        // Personal fields that a Gigya profile, with include=profile,data, and a Renault person record can hold. Keys
        // as broad as "name" or "state" stay readable because vehicle data uses them too.
        "address", "addresses", "addressline1", "addressline2", "addressline3", "street", "postalcode", "zip",
        "zipcode", "city", "birthdate", "birthday", "birthmonth", "birthyear", "age", "gender", "civility", "phones",
        "mobilephone", "landlinephone", "photourl", "thumbnailurl", "profileurl",
    ),
    secretQueryParameters = setOf(
        "login_token", "regtoken", "gigyaassertion", "phvtoken", "providerassertion", "emailid", "loginid",
    ),
    // The Renault gateway puts the person ID and the account ID in the path: /persons/{personId}, /accounts/{accountId}.
    identifierPaths = listOf(IdentifierPath("persons"), IdentifierPath("accounts")),
)
