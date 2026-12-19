package dev.davwheat.kamereonbrowser

import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import dev.zacsweers.metro.createGraph
import platform.UIKit.UIViewController

private val graph: AppGraph by lazy {
    // Reading the repository creates it, which starts restoring the stored session before the first frame.
    createGraph<IosAppGraph>().also { it.sessionRepository }
}

/** Call once at launch, before the first view controller exists, so that the session restores early. */
fun startKamereon() {
    graph
}

fun MainViewController(): UIViewController =
    // The screens pad for the keyboard themselves, as they do with adjustResize on Android. Moving the whole view too would shift it twice.
    ComposeUIViewController(configure = { onFocusBehavior = OnFocusBehavior.DoNothing }) { KamereonContent(graph) }
