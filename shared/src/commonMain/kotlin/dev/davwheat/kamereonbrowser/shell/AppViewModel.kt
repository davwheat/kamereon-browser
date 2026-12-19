package dev.davwheat.kamereonbrowser.shell

import androidx.lifecycle.ViewModel
import dev.davwheat.kamereonbrowser.data.SessionRepository
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.SessionState
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.StateFlow

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class AppViewModel(private val sessionRepository: SessionRepository) : ViewModel() {
    val session: StateFlow<SessionState> = sessionRepository.session

    /** The makers whose sign-in ended without the owner signing out, for the shell to tell the owner. */
    val endedSignIns: StateFlow<List<Brand>> = sessionRepository.endedSignIns

    fun acknowledgeEndedSignIn(brand: Brand) = sessionRepository.acknowledgeEndedSignIn(brand)
}
