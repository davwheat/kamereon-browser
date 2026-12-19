package dev.davwheat.kamereonbrowser.providers.renault

import dev.davwheat.kamereonbrowser.providers.testing.MockResponse
import dev.davwheat.kamereonbrowser.providers.testing.MockServer
import dev.davwheat.kamereonbrowser.providers.testing.RecordedRequest
import dev.davwheat.kamereonbrowser.providers.testing.json
import kotlin.io.encoding.Base64
import kotlin.time.Instant

internal fun MockServer.renaultHosts() = RenaultHosts(
    gigya = url("/gigya/"),
    gateway = url("/gateway/"),
    myRenault = url("/myr/"),
    gigyaApiKey = "test-gigya-key",
    kamereonApiKey = "test-kamereon-key",
)

/** Synthetic values only. None of them belongs to a real account or car. */
internal object RenaultFixtures {
    const val EMAIL = "owner@example.com"
    const val PASSWORD = "correct horse"
    const val LOGIN_TOKEN = "login-token-1"
    const val PERSON_ID = "person-1"
    const val ACCOUNT_ID = "account-renault-1"
    const val DACIA_ACCOUNT_ID = "account-dacia-1"
    const val VIN = "VF1AAAAA555000001"
    const val SPRING_VIN = "UU1DBG10567000002"

    fun gigya(body: String) = MockResponse(200, listOf("Content-Type" to "application/json"), body)

    fun jwt(expiresAt: Instant): String {
        val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        val header = base64.encode("""{"alg":"RS256"}""".encodeToByteArray())
        val payload = base64.encode("""{"exp":${expiresAt.epochSeconds}}""".encodeToByteArray())
        return "$header.$payload.signature"
    }

    val loginOk = gigya(
        """{"statusCode":200,"errorCode":0,"sessionInfo":{"cookieValue":"$LOGIN_TOKEN"},"data":{"personId":"$PERSON_ID"}}""",
    )
    val wrongPassword = gigya("""{"statusCode":403,"errorCode":403042,"errorDetails":"invalid loginID or password"}""")
    val locked = gigya("""{"statusCode":403,"errorCode":403120,"errorDetails":"Account temporarily locked out"}""")
    val pendingTfa = gigya(
        """{"statusCode":403,"errorCode":403101,"errorDetails":"Pending Two-Factor Authentication","regToken":"reg-1"}""",
    )

    fun jwtOk(expiresAt: Instant) = gigya("""{"statusCode":200,"id_token":"${jwt(expiresAt)}"}""")

    val jwtRejected = gigya("""{"statusCode":403,"errorCode":403005,"errorDetails":"Unauthorized user"}""")

    val person = json(
        """{"personId":"$PERSON_ID","accounts":[
            |{"accountId":"old-renault","accountType":"MYRENAULT","accountStatus":"INACTIVE"},
            |{"accountId":"$ACCOUNT_ID","accountType":"MYRENAULT","accountStatus":"ACTIVE"},
            |{"accountId":"$DACIA_ACCOUNT_ID","accountType":"MYDACIA","accountStatus":"ACTIVE"},
            |{"accountId":"sfdc-1","accountType":"SFDC","accountStatus":"ACTIVE"}]}""".trimMargin(),
    )

    val vehicles = json(
        """{"accountId":"$ACCOUNT_ID","vehicleLinks":[
            |{"vin":"$VIN","vehicleDetails":{"vin":"$VIN","model":{"code":"X101VE","label":"ZOE"},
            |  "energy":{"code":"ELEC"},"registrationNumber":"AB-123-CD",
            |  "assets":[{"assetType":"PICTURE","renditions":[
            |    {"resolutionType":"ONE_MYRENAULT_SMALL","url":"https://example.invalid/small.png"},
            |    {"resolutionType":"ONE_MYRENAULT_LARGE","url":"https://example.invalid/large.png"}]}]},
            |  "connectedStatus":{"connected":true,"applicableFeatures":[{"featureId":3001,"status":"ACTIVATED"}]}},
            |{"vin":"$SPRING_VIN","vehicleDetails":{"model":{"code":"XBG1VE","label":"SPRING"},"energy":{"code":"ELEC"}}},
            |{"vin":"VF1BBBBB555000003","vehicleDetails":{"model":{"code":"XJB1SU","label":"CAPTUR"},"energy":{"code":"ESS"}}},
            |{"vehicleDetails":{"model":{"code":"X101VE"}}}]}""".trimMargin(),
    )

    fun battery(power: Double? = 7.4, status: Double = 1.0) = json(
        """{"data":{"type":"Car","id":"$VIN","attributes":{"timestamp":"2026-12-19T08:30:00Z","batteryLevel":64,
            |"batteryTemperature":12,"batteryAutonomy":180,"batteryCapacity":0,"batteryAvailableEnergy":31,"plugStatus":1,
            |"chargingStatus":$status,"chargingRemainingTime":95${power?.let { ""","chargingInstantaneousPower":$it""" }.orEmpty()}}}}"""
            .trimMargin(),
    )

    fun accepted(type: String) = json("""{"data":{"type":"$type","id":"guid-1","attributes":{}}}""")

    fun RecordedRequest.path() = url.encodedPath
}
