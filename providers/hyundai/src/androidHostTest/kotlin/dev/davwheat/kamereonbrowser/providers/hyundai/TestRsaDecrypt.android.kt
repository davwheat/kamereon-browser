package dev.davwheat.kamereonbrowser.providers.hyundai

import java.math.BigInteger
import java.security.KeyFactory
import java.security.spec.RSAPrivateKeySpec
import javax.crypto.Cipher

internal actual fun decryptWithTestKey(ciphertext: ByteArray): ByteArray {
    val spec = RSAPrivateKeySpec(BigInteger(1, TestRsaKey.modulus), BigInteger(1, TestRsaKey.privateExponent))
    val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
    cipher.init(Cipher.DECRYPT_MODE, KeyFactory.getInstance("RSA").generatePrivate(spec))
    return cipher.doFinal(ciphertext)
}
