package dev.davwheat.kamereonbrowser

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import dev.davwheat.kamereonbrowser.shell.AppRoot
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory

@Composable
fun KamereonContent(graph: AppGraph) {
    CompositionLocalProvider(LocalMetroViewModelFactory provides graph.metroViewModelFactory) {
        KamereonTheme {
            AppRoot(graph.features)
        }
    }
}
