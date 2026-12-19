package dev.davwheat.kamereonbrowser.climate.impl.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.davwheat.kamereonbrowser.climate.api.ClimateFeature
import dev.davwheat.kamereonbrowser.climate.impl.ClimateFeatureImpl
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ClimateFeatureModule {
    @Binds
    @Singleton
    internal abstract fun bindClimateFeature(impl: ClimateFeatureImpl): ClimateFeature
}
