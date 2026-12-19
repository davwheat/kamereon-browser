package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSURL
import platform.UIKit.UIApplication

@Composable
internal actual fun rememberMapOpener(): MapOpener = remember {
    MapOpener { location, label, onUnavailable ->
        val url = NSURL.URLWithString(
            "https://maps.apple.com/?ll=${location.latitude},${location.longitude}&q=${percentEncode(label)}",
        )
        if (url == null) {
            onUnavailable()
        } else {
            UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>()) { opened ->
                if (!opened) onUnavailable()
            }
        }
    }
}

private const val UNRESERVED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

// Encodes everything outside RFC 3986's unreserved set, so that a name with "&", "=", "+" or "#" stays one value.
private fun percentEncode(text: String): String = buildString {
    for (byte in text.encodeToByteArray()) {
        val char = (byte.toInt() and 0xFF).toChar()
        if (char in UNRESERVED) {
            append(char)
        } else {
            append('%')
            append((byte.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
        }
    }
}
