package dev.davwheat.kamereonbrowser.data.impl.di

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import java.io.File
import okio.Path.Companion.toOkioPath

@ContributesTo(AppScope::class)
public interface AndroidDataProviders {
    // The same files that `Context.preferencesDataStoreFile` gave the Android-only app, so installs keep their data.
    @Provides
    public fun providePreferencesFiles(context: Context): PreferencesFiles = PreferencesFiles { name ->
        File(context.applicationContext.filesDir, "datastore/$name.preferences_pb").toOkioPath()
    }
}
