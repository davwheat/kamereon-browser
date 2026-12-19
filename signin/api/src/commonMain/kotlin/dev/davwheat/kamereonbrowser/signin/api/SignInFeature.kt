package dev.davwheat.kamereonbrowser.signin.api

import androidx.compose.runtime.Composable

interface SignInFeature {
    /** The full-screen sign-in flow. It ends by changing the session, not by calling back. */
    @Composable
    fun Content()
}
