package dev.davwheat.kamereonbrowser.charge.impl.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.davwheat.kamereonbrowser.charge.api.ChargeFeature
import dev.davwheat.kamereonbrowser.charge.impl.ChargeFeatureImpl
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ChargeFeatureModule {
    @Binds
    @Singleton
    internal abstract fun bindChargeFeature(impl: ChargeFeatureImpl): ChargeFeature
}
