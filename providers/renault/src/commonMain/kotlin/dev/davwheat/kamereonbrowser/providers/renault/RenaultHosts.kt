package dev.davwheat.kamereonbrowser.providers.renault

import io.ktor.http.Url

/** The hosts and public API keys of the Renault group's apps. See docs/renault.md, "Hosts and keys". */
public class RenaultHosts internal constructor(
    internal val gigya: Url,
    internal val gateway: Url,
    internal val myRenault: Url,
    internal val gigyaApiKey: String,
    internal val kamereonApiKey: String,
) {
    public companion object {
        // The keys are the public values that renault-api publishes (const.py: GIGYA_KEY_EU, KAMEREON_APIKEY).
        public val Production: RenaultHosts = RenaultHosts(
            gigya = Url("https://gigya-prod-eu1.renaultgroup.com/"),
            gateway = Url("https://api-wired-prod-1-euw1.wrd-aws.com/"),
            myRenault = Url("https://apis.renault.com/myr/api/v1/"),
            gigyaApiKey = "3_VgdkgtIRH3AdHvJm-cjV2ug2EFE0lxt0IJzMC4MFqZjFpn_GYFXVdNZ19L7wZX0N",
            kamereonApiKey = "YjkKtHmGfaceeuExUDKGxrLZGGvtVS0J",
        )
    }
}

internal object RenaultGatewayDefaults {
    // FR is known to work on every gateway call for owners in every European country, and the app doesn't ask for a
    // country. docs/renault.md, "Country", explains the choice.
    const val COUNTRY = "FR"

    const val JWT_LIFETIME_SECONDS = 1800

    const val JWT_FIELDS = "data.personId,data.gigyaDataCenter"
}
