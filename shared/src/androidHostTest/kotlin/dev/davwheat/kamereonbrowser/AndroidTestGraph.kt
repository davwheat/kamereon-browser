package dev.davwheat.kamereonbrowser

import android.content.Context
import android.content.ContextWrapper
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.createGraphFactory
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertNotNull

/** Proves at compile time that, on Android, the graph needs only the application [Context] from outside. */
@DependencyGraph(AppScope::class)
internal interface AndroidTestGraph : TestAppGraph {
    @DependencyGraph.Factory
    fun interface Factory {
        fun create(@Provides context: Context): AndroidTestGraph
    }
}

// Stands in for the application. The repositories start reading their preferences as soon as they exist, so the
// stub needs a files directory, which a temporary one provides.
internal actual fun createTestAppGraph(): TestAppGraph {
    val filesDir = Files.createTempDirectory("app-graph-test").toFile()
    val application = object : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this

        override fun getFilesDir(): File = filesDir
    }
    return createGraphFactory<AndroidTestGraph.Factory>().create(application)
}

internal class AndroidTestGraphTest {
    @Test
    fun `the graph factory exists`() {
        assertNotNull(createGraphFactory<AndroidTestGraph.Factory>())
    }
}
