package dev.davwheat.kamereonbrowser.providers.net.di

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.darwin.Darwin

@ContributesTo(AppScope::class)
public interface IosNetProviders {
    @Provides
    @SingleIn(AppScope::class)
    public fun provideHttpClientEngine(): HttpClientEngine = Darwin.create {
        // NSURLSession has no separate connect timeout; this idle timeout matches OkHttp's read timeout.
        configureRequest { setTimeoutInterval(45.0) }
    }
}
