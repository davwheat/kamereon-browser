package dev.davwheat.kamereonbrowser.providers.renault.di

import dev.davwheat.kamereonbrowser.providers.api.RedactionRules
import dev.davwheat.kamereonbrowser.providers.renault.RenaultHosts
import dev.davwheat.kamereonbrowser.providers.renault.RenaultRedaction
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides

@ContributesTo(AppScope::class)
public interface RenaultProviders {
    @Provides
    public fun provideRenaultHosts(): RenaultHosts = RenaultHosts.Production

    @Provides
    @IntoSet
    public fun provideRenaultRedaction(): RedactionRules = RenaultRedaction
}
