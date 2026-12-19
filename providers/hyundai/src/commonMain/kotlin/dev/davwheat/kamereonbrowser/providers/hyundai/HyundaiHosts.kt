package dev.davwheat.kamereonbrowser.providers.hyundai

import io.ktor.http.Url

/** The hosts of Hyundai Europe's Bluelink services. See docs/hyundai.md, "Hosts". */
public class HyundaiHosts internal constructor(
    internal val identity: Url,
    internal val cci: Url,
    internal val vehicleApi: Url,
) {
    public companion object {
        // HKC KiaUvoApiEU.py: LOGIN_FORM_HOST, CCI_API_URL, and BASE_URL with port 8080.
        public val Production: HyundaiHosts = HyundaiHosts(
            identity = Url("https://idpconnect-eu.hyundai.com/"),
            cci = Url("https://cci-api-eu.hyundai.com/"),
            vehicleApi = Url("https://prd.eu-ccapi.hyundai.com:8080/"),
        )
    }
}
