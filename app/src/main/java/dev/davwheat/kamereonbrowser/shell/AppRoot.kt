package dev.davwheat.kamereonbrowser.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davwheat.kamereonbrowser.R
import dev.davwheat.kamereonbrowser.data.model.SessionState

private const val ENTERING_SCALE = 0.94f

@Composable
fun AppRoot(features: Features, viewModel: AppViewModel = hiltViewModel()) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val motion = MaterialTheme.motionScheme

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        AnimatedContent(
            targetState = session,
            contentKey = { it::class },
            transitionSpec = {
                fadeIn(motion.slowEffectsSpec()) +
                    scaleIn(motion.slowSpatialSpec(), initialScale = ENTERING_SCALE) togetherWith
                    fadeOut(motion.defaultEffectsSpec())
            },
            label = "session",
        ) { state ->
            when (state) {
                SessionState.Restoring -> RestoringSession()
                SessionState.SignedOut -> features.signIn.Content()
                is SessionState.SignedIn -> MainShell(features)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RestoringSession() {
    val description = stringResource(R.string.restoring_session)
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoadingIndicator(modifier = Modifier.semantics { contentDescription = description })
    }
}
