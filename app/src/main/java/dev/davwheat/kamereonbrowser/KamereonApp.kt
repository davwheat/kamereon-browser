package dev.davwheat.kamereonbrowser

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import dev.davwheat.kamereonbrowser.data.SessionRepository
import javax.inject.Inject

@HiltAndroidApp
class KamereonApp : Application() {
    // Injected eagerly so the stored session starts restoring at launch, before the first screen asks for it.
    @Inject
    lateinit var sessionRepository: SessionRepository
}
