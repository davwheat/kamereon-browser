package dev.davwheat.kamereonbrowser.inspector.impl.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.davwheat.kamereonbrowser.inspector.api.InspectorFeature
import dev.davwheat.kamereonbrowser.inspector.impl.InspectorFeatureImpl
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class InspectorFeatureModule {
    @Binds
    @Singleton
    internal abstract fun bindInspectorFeature(impl: InspectorFeatureImpl): InspectorFeature
}
