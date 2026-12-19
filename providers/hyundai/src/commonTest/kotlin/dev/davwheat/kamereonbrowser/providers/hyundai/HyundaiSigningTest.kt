package dev.davwheat.kamereonbrowser.providers.hyundai

import dev.davwheat.kamereonbrowser.providers.testing.BASE_INSTANT
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

// The expected values were computed apart from this code, with Python's hmac, hashlib, and base64 modules and the
// shapes that HKC's cci_fingerprint.py and evcc's stamps describe.
internal class HyundaiSigningTest {
    private val timestamp = BASE_INSTANT.toEpochMilliseconds()

    @Test
    fun `the fingerprint of an empty body matches an independent HMAC`() {
        assertEquals(1797670800000, timestamp)
        assertEquals(HyundaiFixtures.FINGERPRINT_EMPTY_BODY, CciFingerprint.compute(timestamp))
    }

    @Test
    fun `the fingerprint drops the body's ASCII whitespace`() {
        val body = "{\"accessToken\": \"access-1\",\n \"refreshToken\":\"refresh-1\"}"
        val expected = "f2fce921506cd5f45f6a2d314b6057cdae787cff6ab136ce64ff0339a094899a"
        assertEquals(expected, CciFingerprint.compute(timestamp, body))
        assertEquals(expected, CciFingerprint.compute(timestamp, body.filterNot(Char::isWhitespace)))
    }

    @Test
    fun `the stamp is the application ID and the time in milliseconds XORed with the key`() {
        assertEquals("dGpcIp3dP0dLfkNRUItk/sCdmouaEMW4JAlLv76lGxrWLqMbn3rSay2QPCDOh9DK1RQ=", HyundaiStamp.at(BASE_INSTANT))
        val decoded = Base64.decode(HyundaiStamp.at(BASE_INSTANT + 1.milliseconds))
        val key = Base64.decode(HyundaiConstants.STAMP_CFB_BASE64)
        val plain = ByteArray(decoded.size) { (decoded[it].toInt() xor key[it].toInt()).toByte() }.decodeToString()
        assertEquals("${HyundaiConstants.CCSP_APPLICATION_ID}:1797670800001", plain)
    }

    @Test
    fun `the public key is DER-encoded with a leading zero only where the top bit is set`() {
        assertEquals(
            listOf(0x30, 0x0a, 0x02, 0x03, 0x00, 0x80, 0x01, 0x02, 0x03, 0x01, 0x00, 0x01),
            derRsaPublicKey(byteArrayOf(0x80.toByte(), 0x01), byteArrayOf(0x01, 0x00, 0x01)).map { it.toInt() and 0xff },
        )
        val full = derRsaPublicKey(TestRsaKey.modulus, byteArrayOf(1, 0, 1))
        assertEquals(listOf(0x30, 0x82, 0x01, 0x0a, 0x02, 0x82, 0x01, 0x01, 0x00), full.take(9).map { it.toInt() and 0xff })
        assertEquals(270, full.size)
    }
}
