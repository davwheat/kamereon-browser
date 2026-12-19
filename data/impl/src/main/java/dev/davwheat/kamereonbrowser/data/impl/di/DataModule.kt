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
import dev.davwheat.kamereonbrowser.data.SessionRepository
import dev.davwheat.kamereonbrowser.data.VehicleRepository
import dev.davwheat.kamereonbrowser.data.impl.net.CallLogInterceptor
import dev.davwheat.kamereonbrowser.data.impl.nissan.NissanHosts
import dev.davwheat.kamereonbrowser.data.impl.session.DataStoreSettingsStore
import dev.davwheat.kamereonbrowser.data.impl.session.EncryptedTokenStore
import dev.davwheat.kamereonbrowser.data.impl.session.SessionRepositoryImpl
import dev.davwheat.kamereonbrowser.data.impl.session.SettingsStore
import dev.davwheat.kamereonbrowser.data.impl.session.TokenStore
import dev.davwheat.kamereonbrowser.data.impl.vehicle.CommandTiming
import dev.davwheat.kamereonbrowser.data.impl.vehicle.VehicleRepositoryImpl
import java.time.Clock
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class ApplicationScope

@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class SessionPreferences

@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class SettingsPreferences

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds
    @Singleton
    internal abstract fun bindSessionRepository(impl: SessionRepositoryImpl): SessionRepository

    @Binds
    @Singleton
    internal abstract fun bindVehicleRepository(impl: VehicleRepositoryImpl): VehicleRepository

    @Binds
    @Singleton
    internal abstract fun bindTokenStore(impl: EncryptedTokenStore): TokenStore

    @Binds
    @Singleton
    internal abstract fun bindSettingsStore(impl: DataStoreSettingsStore): SettingsStore
}

@Module
@InstallIn(SingletonComponent::class)
internal object DataProvidersModule {
    @Provides
    @Singleton
    fun provideOkHttpClient(callLog: CallLogInterceptor): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .addInterceptor(callLog)
            .build()

    @Provides
    fun provideClock(): Clock = Clock.systemUTC()

    @Provides
    fun provideNissanHosts(): NissanHosts = NissanHosts.Production

    @Provides
    fun provideCommandTiming(): CommandTiming = CommandTiming()

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    @SessionPreferences
    fun provideSessionPreferences(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("session") }

    @Provides
    @Singleton
    @SettingsPreferences
    fun provideSettingsPreferences(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }
}
