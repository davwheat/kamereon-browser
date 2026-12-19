package dev.davwheat.kamereonbrowser

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.createGraphFactory

@DependencyGraph(AppScope::class)
interface AndroidAppGraph : AppGraph {
    @DependencyGraph.Factory
    fun interface Factory {
        fun create(@Provides applicationContext: Context): AndroidAppGraph
    }
}

fun createAppGraph(applicationContext: Context): AppGraph =
    createGraphFactory<AndroidAppGraph.Factory>().create(applicationContext)
