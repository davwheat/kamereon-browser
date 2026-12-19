package dev.davwheat.kamereonbrowser.providers.nissan.di

import dev.davwheat.kamereonbrowser.providers.api.RedactionRules
import dev.davwheat.kamereonbrowser.providers.nissan.NissanHosts
import dev.davwheat.kamereonbrowser.providers.nissan.NissanRedaction
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides

@ContributesTo(AppScope::class)
public interface NissanProviders {
    @Provides
    public fun provideNissanHosts(): NissanHosts = NissanHosts.Production

    @Provides
    @IntoSet
    public fun provideNissanRedaction(): RedactionRules = NissanRedaction
}
