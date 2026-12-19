package dev.davwheat.kamereonbrowser.data.impl.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import dev.davwheat.kamereonbrowser.data.impl.vehicle.CommandTiming
import dev.davwheat.kamereonbrowser.data.impl.vehicle.PinBroker
import dev.davwheat.kamereonbrowser.providers.api.ApplicationScope
import dev.davwheat.kamereonbrowser.providers.api.PinPrompter
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Binds
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.Qualifier
import dev.zacsweers.metro.SingleIn
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okio.Path

@Qualifier
@Retention(AnnotationRetention.BINARY)
public annotation class SessionPreferences

@Qualifier
@Retention(AnnotationRetention.BINARY)
public annotation class SettingsPreferences

@Qualifier
@Retention(AnnotationRetention.BINARY)
public annotation class DisplayPreferences

/** Where each preferences file lives. Contributed by each platform. */
public fun interface PreferencesFiles {
    /** The path of the preferences file called [name]. */
    public fun path(name: String): Path
}

@ContributesTo(AppScope::class)
public interface DataProviders {
    // A binding rather than `@ContributesBinding` on the broker, which would hide the broker type that the vehicle
    // repository injects.
    @Binds
    public val PinBroker.bindPinPrompter: PinPrompter

    @Provides
    public fun provideClock(): Clock = Clock.System

    @Provides
    public fun provideCommandTiming(): CommandTiming = CommandTiming()

    @Provides
    @SingleIn(AppScope::class)
    @ApplicationScope
    public fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @SingleIn(AppScope::class)
    @SessionPreferences
    public fun provideSessionPreferences(files: PreferencesFiles): DataStore<Preferences> =
        PreferenceDataStoreFactory.createWithPath { files.path("session") }

    @Provides
    @SingleIn(AppScope::class)
    @SettingsPreferences
    public fun provideSettingsPreferences(files: PreferencesFiles): DataStore<Preferences> =
        PreferenceDataStoreFactory.createWithPath { files.path("settings") }

    // A separate file from the session's settings, which sign-out clears.
    @Provides
    @SingleIn(AppScope::class)
    @DisplayPreferences
    public fun provideDisplayPreferences(files: PreferencesFiles): DataStore<Preferences> =
        PreferenceDataStoreFactory.createWithPath { files.path("display") }
}
