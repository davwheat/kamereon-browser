package dev.davwheat.kamereonbrowser.signin.api

import androidx.compose.runtime.Composable
import dev.davwheat.kamereonbrowser.data.model.Brand

interface SignInFeature {
    /** The full-screen sign-in flow. It ends by changing the session, not by calling back. */
    @Composable
    fun Content()

    /**
     * The sign-in flow for one more maker, opened from inside the app, without the demo. Starts at [brand]'s form when
     * given. Calls [onSignedIn] once the new account is signed in, and [onBack] when the owner leaves without one.
     */
    @Composable
    fun AddAccount(brand: Brand?, onBack: () -> Unit, onSignedIn: () -> Unit)
}
