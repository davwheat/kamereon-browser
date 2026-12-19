package dev.davwheat.kamereonbrowser.providers.hyundai

import java.math.BigInteger
import java.security.KeyFactory
import java.security.spec.RSAPublicKeySpec
import javax.crypto.Cipher

internal actual fun rsaPkcs1Encrypt(modulus: ByteArray, exponent: ByteArray, plaintext: ByteArray): ByteArray {
    val key = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(BigInteger(1, modulus), BigInteger(1, exponent)))
    val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
    cipher.init(Cipher.ENCRYPT_MODE, key)
    return cipher.doFinal(plaintext)
}
