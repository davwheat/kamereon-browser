package dev.davwheat.kamereonbrowser.providers.net.platform

import java.security.SecureRandom
import java.util.Locale

private val random = SecureRandom()

public actual fun deviceLocale(): DeviceLocale = Locale.getDefault().let { DeviceLocale(it.language, it.country) }

public actual fun secureRandomBytes(size: Int): ByteArray = ByteArray(size).also(random::nextBytes)
