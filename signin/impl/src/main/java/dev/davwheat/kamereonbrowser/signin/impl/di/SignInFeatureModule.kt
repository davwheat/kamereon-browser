package dev.davwheat.kamereonbrowser.signin.impl.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.davwheat.kamereonbrowser.signin.api.SignInFeature
import dev.davwheat.kamereonbrowser.signin.impl.SignInFeatureImpl
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SignInFeatureModule {
    @Binds
    @Singleton
    internal abstract fun bindSignInFeature(impl: SignInFeatureImpl): SignInFeature
}
