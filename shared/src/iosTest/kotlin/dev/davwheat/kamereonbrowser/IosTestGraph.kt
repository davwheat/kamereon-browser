package dev.davwheat.kamereonbrowser

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.createGraph

/** Proves that the contributions make a complete graph on iOS, with nothing supplied from outside. */
@DependencyGraph(AppScope::class)
internal interface IosTestGraph : TestAppGraph

internal actual fun createTestAppGraph(): TestAppGraph = createGraph<IosTestGraph>()
