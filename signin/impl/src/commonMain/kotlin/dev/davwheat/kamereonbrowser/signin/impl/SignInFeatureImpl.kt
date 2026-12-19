package dev.davwheat.kamereonbrowser.signin.impl

import androidx.compose.runtime.Composable
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.signin.api.SignInFeature
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

@Inject
@ContributesBinding(AppScope::class)
@SingleIn(AppScope::class)
class SignInFeatureImpl : SignInFeature {
    @Composable
    override fun Content() {
        SignInRoute()
    }

    @Composable
    override fun AddAccount(brand: Brand?, onBack: () -> Unit, onSignedIn: () -> Unit) {
        AddAccountRoute(brand = brand, onBack = onBack, onSignedIn = onSignedIn)
    }
}
