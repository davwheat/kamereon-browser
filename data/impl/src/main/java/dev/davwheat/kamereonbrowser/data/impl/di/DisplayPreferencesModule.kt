package dev.davwheat.kamereonbrowser.data.impl.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.davwheat.kamereonbrowser.data.DisplayPreferencesRepository
import dev.davwheat.kamereonbrowser.data.impl.preferences.DisplayPreferencesRepositoryImpl
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class DisplayPreferences

@Module
@InstallIn(SingletonComponent::class)
abstract class DisplayPreferencesModule {
    @Binds
    @Singleton
    internal abstract fun bindDisplayPreferencesRepository(
        impl: DisplayPreferencesRepositoryImpl,
    ): DisplayPreferencesRepository

    internal companion object {
        // A separate file from the session's settings, which sign-out clears.
        @Provides
        @Singleton
        @DisplayPreferences
        fun provideDisplayPreferences(@ApplicationContext context: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("display") }
    }
}
