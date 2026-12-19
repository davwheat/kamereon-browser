package dev.davwheat.kamereonbrowser.providers.hyundai.di

import dev.davwheat.kamereonbrowser.providers.api.RedactionRules
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiHosts
import dev.davwheat.kamereonbrowser.providers.hyundai.HyundaiRedaction
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides

@ContributesTo(AppScope::class)
public interface HyundaiProviders {
    @Provides
    public fun provideHyundaiHosts(): HyundaiHosts = HyundaiHosts.Production

    @Provides
    @IntoSet
    public fun provideHyundaiRedaction(): RedactionRules = HyundaiRedaction
}
