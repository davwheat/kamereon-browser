package dev.davwheat.kamereonbrowser.signin.impl

import androidx.compose.runtime.Composable
import dev.davwheat.kamereonbrowser.signin.api.SignInFeature
import javax.inject.Inject

class SignInFeatureImpl @Inject constructor() : SignInFeature {
    @Composable
    override fun Content() {
        SignInRoute()
    }
}
