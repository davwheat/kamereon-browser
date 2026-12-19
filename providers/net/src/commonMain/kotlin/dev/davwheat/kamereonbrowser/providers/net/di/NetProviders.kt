package dev.davwheat.kamereonbrowser.providers.net.di

import dev.davwheat.kamereonbrowser.providers.net.kamereonHttpClient
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine

@ContributesTo(AppScope::class)
public interface NetProviders {
    @Provides
    @SingleIn(AppScope::class)
    public fun provideHttpClient(engine: HttpClientEngine): HttpClient = kamereonHttpClient(engine)
}
