package dev.davwheat.kamereonbrowser.providers.hyundai

/**
 * Every value that Hyundai can change with an app release, in one place. When Hyundai's servers reject the sign-in
 * with a fingerprint error (`9035`, `9036`, or `9037`), compare this file with the newest release of
 * hyundai_kia_connect_api (HKC) and evcc. See docs/hyundai.md for how to update it.
 *
 * Nothing here was checked against Hyundai's servers by this app. Each value comes from the source named next to it.
 * The values from HKC and evcc are used under the MIT licence. The notices are in
 * app/ui/src/commonMain/composeResources/files/licenses/, so both apps ship them.
 */
internal object HyundaiConstants {
    // HKC KiaUvoApiEU.py (ONEAPP_CLIENT_ID, ONEAPP_REDIRECT_URI, CCI_PACKAGE_ID); evcc vehicle/bluelink/cci.go.
    const val ONEAPP_CLIENT_ID = "4f4953b5-02e1-4dbc-8599-87e983ee1be5"
    const val ONEAPP_REDIRECT_URI = "https://oneapp.hyundai.com/redirect"
    const val PACKAGE_ID = "com.hyundai.oneapp.eu"

    // HKC cci_fingerprint.py: the Android OneApp 1.4.0 build identity that the fingerprint gate checks.
    const val CLIENT_NAME = "HyundaiEU"
    const val CLIENT_VERSION = "1.4.0"
    const val CLIENT_OS_CODE = "android"
    const val CLIENT_OS_VERSION = "14"
    const val CLIENT_DEVICE_MODEL = "SM-S918B"
    const val NOTIFICATION_PROVIDER = "FCM"
    const val CCI_USER_AGENT = "okhttp/4.12.0"
    const val BRAND_LABEL = "Hyundai"
    const val REGION = "eu"

    // HKC cci_fingerprint.py _FINGERPRINT_KEYS["Hyundai"]: secret, piece, and suffix, recovered from the Android
    // OneApp 1.4.0 build. They rotate with app releases.
    val FINGERPRINT_KEY_PIECES = listOf("OsZDfDuCyVX", "yfqjCoA2JbX", "2MrLpGwNBC")

    // HKC KiaUvoApiEU.py login: the OneApp WebView's user agent for the identity pages.
    const val WEB_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36_CCS_APP_AOS"

    // HKC KiaUvoApiEU.py (CCSP_SERVICE_ID, APP_ID) and evcc vehicle/bluelink.go: the CCSP service and application IDs
    // for Hyundai Europe.
    const val CCSP_SERVICE_ID = "6d477c38-3ca4-4cf3-9557-2a1929a94654"
    const val CCSP_APPLICATION_ID = "014d2225-8495-4735-812d-2616334fd15d"

    // HKC KiaUvoApiEU.py (CFB) and evcc vehicle/bluelink.go (Cfb): the key that the Stamp header is XORed with.
    const val STAMP_CFB_BASE64 = "RFtoRq/vDXJmRndoZaZQyfOot7OrIqGVFj96iY2WL3yyH5Z/pUvlUhqmCxD2t+D65SQ="

    // HKC cci_auth.py USER_AGENT_OK_HTTP: the vehicle API's clients send this one.
    const val VEHICLE_USER_AGENT = "okhttp/3.12.0"
}
