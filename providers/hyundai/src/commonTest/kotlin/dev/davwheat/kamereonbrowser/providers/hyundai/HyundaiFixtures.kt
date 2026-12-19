package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.providers.api.PinPrompter
import dev.davwheat.kamereonbrowser.providers.testing.BASE_INSTANT
import dev.davwheat.kamereonbrowser.providers.testing.MockResponse
import dev.davwheat.kamereonbrowser.providers.testing.MockServer
import dev.davwheat.kamereonbrowser.providers.testing.RecordedRequest
import dev.davwheat.kamereonbrowser.providers.testing.html
import dev.davwheat.kamereonbrowser.providers.testing.redirect
import kotlin.time.Duration.Companion.hours

internal fun MockServer.hyundaiHosts() = HyundaiHosts(
    identity = url("/idp/"),
    cci = url("/cci/"),
    vehicleApi = url("/ccapi/"),
)

internal fun hyundaiJson(body: String, code: Int = 200) =
    MockResponse(code, listOf("Content-Type" to "application/json;charset=UTF-8"), body)

/** Synthetic values only. None of them belongs to a real account or car. */
internal object HyundaiFixtures {
    const val EMAIL = "owner@example.com"
    const val PASSWORD = "correct horse"
    const val DEVICE_ID = "0f1e2d3c-4b5a-4968-8776-655443322110"
    const val CODE = "auth-code-1"
    const val CCS_TOKEN = "ccs-token-1"
    const val CONTROL_TOKEN = "control-token-1"

    const val CCS2_VIN = "KMHKR81CPNU000001"
    const val CCS2_ID = "11111111-2222-4333-8444-555555555555"
    const val LEGACY_VIN = "KMHC851CGLU000002"
    const val LEGACY_ID = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"
    const val PETROL_VIN = "TMAJ381AAMJ000003"

    // HKC cci_fingerprint.py, computed with Python's hmac and hashlib for the X-Timestamp of BASE_INSTANT
    // (1797670800000) and an empty body.
    const val FINGERPRINT_EMPTY_BODY = "fbfdbcca56d070e9de47e45b77a39d1904e3c1c399883416c6dbea78f1cb8ba7"

    val tokens = CciTokens(
        accessToken = "cci-access-1",
        refreshToken = "cci-refresh-1",
        exchangeableAccessToken = "exchangeable-access-1",
        exchangeableRefreshToken = "exchangeable-refresh-1",
        nonCcsToken = "non-ccs-1",
        nonCcsRefreshToken = "non-ccs-refresh-1",
        idToken = "id-token-1",
    )

    fun credentials(ccsValid: Boolean = true, pinAttemptsLeft: Int? = null) = HyundaiCredentials(
        tokens = tokens,
        ccs = CcsToken(CCS_TOKEN, if (ccsValid) BASE_INSTANT + 1.hours else BASE_INSTANT - 1.hours),
        deviceId = DEVICE_ID,
        pinAttemptsLeft = pinAttemptsLeft,
    )

    val tokenResponse = hyundaiJson(
        """{"accessToken":"cci-access-1","refreshToken":"cci-refresh-1","nonCcsToken":"non-ccs-1",
           "exchangeableAccessToken":"exchangeable-access-1","exchangeableRefreshToken":"exchangeable-refresh-1",
           "nonCcsRefreshToken":"non-ccs-refresh-1","idToken":"id-token-1","expiresIn":3599}""",
    )

    fun exchangeResponse(token: String = CCS_TOKEN, expiresTime: Long = 3600) =
        hyundaiJson("""{"accessToken":"$token","expiresTime":$expiresTime}""")

    val certs = hyundaiJson(
        """{"retCode":"S","retValue":{"kty":"RSA","kid":"kid-1","n":"${TestRsaKey.MODULUS_BASE64URL}","e":"${TestRsaKey.EXPONENT_BASE64URL}"}}""",
    )

    fun gate(code: Int) = hyundaiJson("""{"code":"$code","message":"gate"}""", 400)

    /** Answers the identity pages for a sign-in that ends with [signInAnswer]. */
    fun identityRoute(request: RecordedRequest, signInAnswer: MockResponse): MockResponse? {
        val path = request.url.encodedPath
        return when {
            path.endsWith("/oauth2/authorize") -> redirect("/idp/login?state=ccsp")
            path == "/idp/login" -> html("<html><body>Sign in</body></html>")
            path.endsWith("/accounts/certs") -> certs
            path.endsWith("/account/signin") -> signInAnswer
            else -> null
        }
    }

    val codeRedirect = redirect("https://oneapp.hyundai.com/redirect?code=$CODE&state=ccsp")

    val vehicles = hyundaiJson(
        """{"retCode":"S","resCode":"0000","msgId":"m-1","resMsg":{"vehicles":[
          {"vin":"$CCS2_VIN","vehicleId":"$CCS2_ID","vehicleName":"IONIQ 5","nickname":"Ioniq","type":"EV","year":"2023",
           "detailInfo":{"outColor":"A2B","saleCarmdlEnNm":"IONIQ 5"},"ccuCCS2ProtocolSupport":1},
          {"vin":"$LEGACY_VIN","vehicleId":"$LEGACY_ID","vehicleName":"KONA","type":"EV","year":"2020","ccuCCS2ProtocolSupport":0},
          {"vin":"$PETROL_VIN","vehicleId":"99999999-8888-4777-8666-555555555555","vehicleName":"i30","type":"GN","year":"2021"}
        ]}}""",
    )

    val ccs2Status = hyundaiJson(
        """{"retCode":"S","resCode":"0000","msgId":"m-2","resMsg":{"state":{"Vehicle":{
          "Date":"20261219085500.123",
          "Drivetrain":{"Odometer":12345.6,"FuelSystem":{"DTE":{"Total":350,"Unit":1}}},
          "Green":{
            "BatteryManagement":{"BatteryRemain":{"Ratio":72.5,"Value":187200.0},"BatteryCapacity":{"Value":280800.0}},
            "ChargingInformation":{"Charging":{"State":1,"RemainTime":95,"RemainTimeUnit":1},
              "ConnectorFastening":{"State":1},"TargetSoC":{"Standard":80,"Quick":90}},
            "Electric":{"SmartGrid":{"RealTimePower":10.5}}},
          "Cabin":{"HVAC":{"Row1":{"Driver":{"Temperature":{"Value":"21.5","Unit":0},"Blower":{"SpeedLevel":3}}},
            "OutsideTemperature":{"Value":"4","Unit":0}}},
          "Location":{"GeoCoord":{"Latitude":52.52,"Longitude":13.405},"Heading":90,
            "TimeStamp":{"Year":2026,"Mon":12,"Day":19,"Hour":9,"Min":50,"Sec":0}}
        }}}}""",
    )

    val legacyStatus = hyundaiJson(
        """{"retCode":"S","resCode":"0000","msgId":"m-3","resMsg":{"vehicleStatusInfo":{
          "vehicleStatus":{"time":"20261219095500","airCtrlOn":false,"airTemp":{"value":"0EH","unit":0},
            "evStatus":{"batteryStatus":64,"batteryCharge":false,"batteryPlugin":0,
              "remainTime2":{"atc":{"value":300,"unit":1}},
              "drvDistance":[{"rangeByFuel":{"evModeRange":{"value":150,"unit":2},"totalAvailableRange":{"value":150,"unit":2}}}],
              "reservChargeInfos":{"targetSOClist":[{"plugType":0,"targetSOClevel":80},{"plugType":1,"targetSOClevel":90}]}}},
          "vehicleLocation":{"coord":{"lat":51.5,"lon":-0.12},"head":180,"time":"20261219094000"},
          "odometer":{"value":1000,"unit":2}}}}""",
    )

    val parkedLocation = hyundaiJson(
        """{"retCode":"S","resCode":"0000","msgId":"m-4","resMsg":{"gpsDetail":{"coord":{"lat":48.1,"lon":11.5},"head":45,"time":"20261219093000"}}}""",
    )

    fun accepted(messageId: String) = hyundaiJson("""{"retCode":"S","resCode":"0000","msgId":"$messageId"}""")

    fun failure(resCode: String, code: Int = 400) =
        hyundaiJson("""{"retCode":"F","resCode":"$resCode","resMsg":"failure $resCode","msgId":"m-f"}""", code)
}

/** Answers the PIN prompts from a script, and records what the app showed. */
internal class ScriptedPins(vararg answers: String?) : PinPrompter {
    private val remaining = ArrayDeque(answers.toList())
    val prompts = mutableListOf<Pair<Int?, Boolean>>()
    var stoppedWith: Int? = null
    var stopped = false
    var tryAgainWhenStopped = false

    override suspend fun requestPin(brand: Brand, attemptsLeft: Int?, previousAttemptWrong: Boolean): String? {
        prompts += attemptsLeft to previousAttemptWrong
        return remaining.removeFirstOrNull()
    }

    override suspend fun reportStopped(brand: Brand, attemptsLeft: Int?): Boolean {
        stopped = true
        stoppedWith = attemptsLeft
        return tryAgainWhenStopped
    }
}
