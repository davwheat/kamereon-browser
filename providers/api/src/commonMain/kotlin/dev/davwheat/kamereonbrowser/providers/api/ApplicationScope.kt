package dev.davwheat.kamereonbrowser.providers.api

import dev.zacsweers.metro.Qualifier

/** The `CoroutineScope` that lives as long as the app, for work that outlives the screen that starts it. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
public annotation class ApplicationScope
