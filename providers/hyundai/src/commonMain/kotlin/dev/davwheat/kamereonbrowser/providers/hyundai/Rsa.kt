package dev.davwheat.kamereonbrowser.providers.hyundai

/**
 * Encrypts [plaintext] with RSA and PKCS #1 v1.5 padding, using the public key that [modulus] and [exponent] give as
 * unsigned big-endian bytes.
 */
internal expect fun rsaPkcs1Encrypt(modulus: ByteArray, exponent: ByteArray, plaintext: ByteArray): ByteArray

/** The DER encoding of a PKCS #1 `RSAPublicKey`, the form that Apple's Security framework imports. */
internal fun derRsaPublicKey(modulus: ByteArray, exponent: ByteArray): ByteArray = derSequenceOfIntegers(modulus, exponent)

/** A DER `SEQUENCE` of unsigned big-endian integers. */
internal fun derSequenceOfIntegers(vararg values: ByteArray): ByteArray =
    derElement(DER_SEQUENCE, values.fold(ByteArray(0)) { content, value -> content + derInteger(value) })

private const val DER_SEQUENCE = 0x30
private const val DER_INTEGER = 0x02

private fun derInteger(unsigned: ByteArray): ByteArray {
    val significant = unsigned.dropWhile { it == 0.toByte() }.toByteArray()
    val trimmed = if (significant.isEmpty()) byteArrayOf(0) else significant
    // A set top bit would make the integer negative, so it needs a leading zero.
    val value = if (trimmed[0].toInt() and 0x80 != 0) byteArrayOf(0) + trimmed else trimmed
    return derElement(DER_INTEGER, value)
}

private fun derElement(tag: Int, content: ByteArray): ByteArray = byteArrayOf(tag.toByte()) + derLength(content.size) + content

private fun derLength(length: Int): ByteArray {
    if (length < 0x80) return byteArrayOf(length.toByte())
    val bytes = generateSequence(length) { it ushr 8 }.takeWhile { it > 0 }.map { it.toByte() }.toList().reversed()
    return byteArrayOf((0x80 or bytes.size).toByte()) + bytes.toByteArray()
}
