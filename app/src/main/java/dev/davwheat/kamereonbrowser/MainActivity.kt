package dev.davwheat.kamereonbrowser

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import dev.davwheat.kamereonbrowser.shell.AppRoot
import dev.davwheat.kamereonbrowser.shell.Features
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var features: Features

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            KamereonTheme {
                AppRoot(features)
            }
        }
    }
}
