package dev.davwheat.kamereonbrowser.providers.net.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import java.util.concurrent.TimeUnit

@ContributesTo(AppScope::class)
public interface AndroidNetProviders {
    @Provides
    @SingleIn(AppScope::class)
    public fun provideHttpClientEngine(): HttpClientEngine = OkHttp.create {
        config {
            connectTimeout(20, TimeUnit.SECONDS)
            readTimeout(45, TimeUnit.SECONDS)
        }
    }
}
