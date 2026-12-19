package dev.davwheat.kamereonbrowser.providers.net.platform

/** The device's language and region codes, such as `en` and `GB`. Either can be empty. */
public data class DeviceLocale(val language: String, val country: String)

public expect fun deviceLocale(): DeviceLocale

/** Bytes from the platform's cryptographically secure random number generator. */
public expect fun secureRandomBytes(size: Int): ByteArray
