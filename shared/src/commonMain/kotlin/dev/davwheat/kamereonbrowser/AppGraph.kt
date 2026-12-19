package dev.davwheat.kamereonbrowser

import androidx.lifecycle.ViewModel
import dev.davwheat.kamereonbrowser.data.SessionRepository
import dev.davwheat.kamereonbrowser.shell.Features
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metrox.viewmodel.MetroViewModelFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ViewModelGraph
import kotlin.reflect.KClass

/**
 * What the app needs from dependency injection. Each platform extends this with its own annotated graph,
 * because a graph in common code can't see bindings that a platform source set contributes.
 */
interface AppGraph : ViewModelGraph {
    val features: Features

    val sessionRepository: SessionRepository
}

@Inject
@ContributesBinding(AppScope::class)
@SingleIn(AppScope::class)
class AppViewModelFactory(
    override val viewModelProviders: Map<KClass<out ViewModel>, () -> ViewModel>,
    override val assistedFactoryProviders: Map<KClass<out ViewModel>, () -> ViewModelAssistedFactory>,
) : MetroViewModelFactory()
