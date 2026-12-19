package dev.davwheat.kamereonbrowser.car.impl

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberMapOpener(): MapOpener {
    val context = LocalContext.current
    return remember(context) {
        MapOpener { location, label, onUnavailable ->
            val coordinates = "${location.latitude},${location.longitude}"
            val uri = Uri.parse("geo:$coordinates?q=$coordinates(${Uri.encode(label)})")
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            } catch (_: ActivityNotFoundException) {
                onUnavailable()
            }
        }
    }
}
