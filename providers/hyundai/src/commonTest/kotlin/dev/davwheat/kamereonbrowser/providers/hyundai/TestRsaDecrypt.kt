package dev.davwheat.kamereonbrowser.providers.hyundai

/** Decrypts with the private half of [TestRsaKey], through the platform's own RSA. */
internal expect fun decryptWithTestKey(ciphertext: ByteArray): ByteArray
