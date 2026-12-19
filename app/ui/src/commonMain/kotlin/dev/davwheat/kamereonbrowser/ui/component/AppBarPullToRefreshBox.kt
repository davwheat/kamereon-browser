package dev.davwheat.kamereonbrowser.ui.component

import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import dev.davwheat.kamereonbrowser.ui.haptics.LocalAppHaptics
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

private const val ExpandedFractionTolerance = 0.01f

/**
 * Pull to refresh for content under a scrolling top app bar. Put it in the scaffold's content slot
 * and don't also give the scaffold the bar's nested scroll connection.
 *
 * The bar sits closer to the content than the indicator, so a pull expands the bar before the
 * indicator appears and a swipe up hides the indicator before the bar collapses. The indicator only
 * responds to a drag that starts with the bar fully expanded and doesn't scroll the content or the
 * bar on the way down.
 *
 * @param indicator the refresh indicator. A screen that draws over its own content replaces this with an
 *   empty slot and shows [PullToRefreshDefaults.LoadingIndicator] for [state] above that drawing.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppBarPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
    state: PullToRefreshState = rememberPullToRefreshState(),
    indicator: @Composable BoxScope.() -> Unit = {
        PullToRefreshDefaults.LoadingIndicator(
            state = state,
            isRefreshing = isRefreshing,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    },
    content: @Composable BoxScope.() -> Unit,
) {
    val pullState = state
    val haptics = LocalAppHaptics.current
    LaunchedEffect(pullState, haptics) {
        snapshotFlow { pullState.distanceFraction >= 1f }
            .distinctUntilChanged()
            .collect { pastThreshold -> if (pastThreshold && !pullState.isAnimating) haptics.thresholdReached() }
    }
    val gate = remember(scrollBehavior) { PullGate(scrollBehavior) }
    Box(
        modifier
            .pullToRefresh(isRefreshing = isRefreshing, state = pullState, onRefresh = onRefresh)
            .pointerInput(gate) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    gate.onGestureStart()
                }
            }
            .nestedScroll(gate),
    ) {
        Box(Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection), content = content)
        indicator()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private class PullGate(private val scrollBehavior: TopAppBarScrollBehavior) : NestedScrollConnection {
    private var armed = true

    fun onGestureStart() {
        armed = scrollBehavior.state.collapsedFraction < ExpandedFractionTolerance
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (consumed.y > 0f) armed = false
        return if (!armed && available.y > 0f) Offset(0f, available.y) else Offset.Zero
    }
}
