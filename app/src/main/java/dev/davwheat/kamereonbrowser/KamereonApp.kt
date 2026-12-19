package dev.davwheat.kamereonbrowser

import android.app.Application

class KamereonApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = createAppGraph(this)
        // Reading the repository creates it, which starts restoring the stored session before the first screen asks for it.
        graph.sessionRepository
    }
}
