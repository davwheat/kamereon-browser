package dev.davwheat.kamereonbrowser.providers.hyundai

import kotlin.io.encoding.Base64
import kotlin.time.Instant
import okio.ByteString.Companion.encodeUtf8

/**
 * The X-Fingerprint header that Hyundai's CCI sign-in service checks: an HMAC-SHA256 over the app's identity, the
 * timestamp, and the request body. The key and message shapes come from HKC cci_fingerprint.py.
 */
internal object CciFingerprint {
    private val IDENTITY = HyundaiConstants.PACKAGE_ID + HyundaiConstants.CLIENT_NAME +
        HyundaiConstants.CLIENT_VERSION + HyundaiConstants.CLIENT_OS_CODE

    // Java's \s, which the app uses: only ASCII whitespace.
    private val ASCII_WHITESPACE = Regex("[ \\t\\n\\u000B\\f\\r]+")

    fun compute(timestampMillis: Long, body: String = ""): String {
        val key = IDENTITY + HyundaiConstants.FINGERPRINT_KEY_PIECES.joinToString("")
        val message = IDENTITY + HyundaiConstants.CLIENT_OS_VERSION + timestampMillis + body.replace(ASCII_WHITESPACE, "")
        return message.encodeUtf8().hmacSha256(key.encodeUtf8()).hex()
    }
}

/**
 * The Stamp header that the vehicle API wants: the application ID and the time, XORed with a fixed key.
 *
 * HKC uses the time in seconds and drops the key's last bytes. evcc and bluelinky use milliseconds, which fill the
 * key exactly, so this follows them.
 */
internal object HyundaiStamp {
    private val key = Base64.decode(HyundaiConstants.STAMP_CFB_BASE64)

    fun at(now: Instant): String {
        val raw = "${HyundaiConstants.CCSP_APPLICATION_ID}:${now.toEpochMilliseconds()}".encodeToByteArray()
        check(raw.size == key.size) { "The stamp is ${raw.size} bytes, but the key is ${key.size}" }
        return Base64.encode(ByteArray(raw.size) { (raw[it].toInt() xor key[it].toInt()).toByte() })
    }
}
