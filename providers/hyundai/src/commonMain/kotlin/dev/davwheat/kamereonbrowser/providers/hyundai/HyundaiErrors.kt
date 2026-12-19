package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.net.parseJsonOrNull
import dev.davwheat.kamereonbrowser.providers.net.primitive
import dev.davwheat.kamereonbrowser.providers.net.string
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull

/** A vehicle API answer with `retCode` `F`. [resCode] is Hyundai's code, such as `4004`. */
internal class HyundaiApiException(error: ApiError, val resCode: String?) : ApiException(error)

/**
 * Hyundai's error codes and what to tell the owner. The codes come from HKC's EU_ERROR_CODE_TABLE.md and
 * ApiImplType1.py (the resCode to exception map).
 */
internal object HyundaiErrors {
    const val NO_DATA = "5921"
    const val TEMPORARILY_UNAVAILABLE = "5031"
    const val CONTROL_TOKEN_INVALID = "4032"
    const val AUTHENTICATION = "7501"

    // HKC ApiImplType1.py: "Exceeds number of requests".
    val RATE_LIMITED = setOf("5091")

    private val MESSAGES = mapOf(
        "4002" to "Hyundai didn't accept this app's device ID. Sign out and sign in again.",
        "4003" to "Hyundai didn't accept the PIN.",
        "4004" to "The car is already carrying out the same command.",
        "4005" to "This car doesn't accept that command.",
        CONTROL_TOKEN_INVALID to "Hyundai's permission to send commands ran out. Send the command again.",
        "4081" to "The car didn't answer in time. It might be out of mobile coverage.",
        "9999" to "The car didn't answer in time. It might be out of mobile coverage.",
        "4126" to "The car is in offline mode, so it can't receive commands.",
        "CC06" to "The car's 12-volt battery is too low for commands.",
        "4007" to "The car's 12-volt battery is too low for commands.",
        TEMPORARILY_UNAVAILABLE to "Hyundai's servers are unavailable for a while. Try again later.",
        NO_DATA to "The car hasn't sent this reading yet.",
        "BK03" to "Hyundai warns that this account sends too many requests. Wait before you try again.",
        "PE01" to "Hyundai wants the PIN before this command.",
    ) + RATE_LIMITED.associateWith { "Hyundai limits how many requests an account can make in a day. Try again tomorrow." }

    /** The code from a vehicle API envelope (`resCode`) or a CCI error (`code`, `errCode`). */
    fun code(body: String): String? {
        val root = parseJsonOrNull(body) as? JsonObject ?: return null
        return root.string("resCode")?.takeIf { root.string("retCode") != "S" }
            ?: root.primitive("code")?.contentOrNull?.takeIf(String::isNotBlank)
            ?: root.string("errCode")
    }

    /** A message for the owner when the code is known, else the server's own message. */
    fun message(body: String): String? {
        val code = code(body)
        code?.let(MESSAGES::get)?.let { return it }
        val root = parseJsonOrNull(body) as? JsonObject ?: return null
        val text = root.string("resMsg") ?: root.string("message") ?: root.string("errMsg") ?: root.string("error")
        return listOfNotNull(code, text).joinToString(": ").ifEmpty { null }
    }
}
