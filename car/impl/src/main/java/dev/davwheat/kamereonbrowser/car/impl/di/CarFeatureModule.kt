package dev.davwheat.kamereonbrowser.car.impl.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.davwheat.kamereonbrowser.car.api.CarFeature
import dev.davwheat.kamereonbrowser.car.impl.CarFeatureImpl
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CarFeatureModule {
    @Binds
    @Singleton
    internal abstract fun bindCarFeature(impl: CarFeatureImpl): CarFeature
}
