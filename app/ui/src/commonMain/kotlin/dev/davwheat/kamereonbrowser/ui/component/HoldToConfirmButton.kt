package dev.davwheat.kamereonbrowser.ui.component

import dev.davwheat.kamereonbrowser.ui.haptics.LocalAppHaptics
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.ui.resources.Res
import dev.davwheat.kamereonbrowser.ui.resources.sym_campaign
import dev.davwheat.kamereonbrowser.ui.resources.sym_info
import dev.davwheat.kamereonbrowser.ui.resources.ui_hold_holding
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** The moments of a hold that the owner can feel: the place to add feedback such as haptics. */
enum class HoldPhase { Started, Confirmed, Cancelled }

object HoldToConfirmDefaults {
    val HoldTime: Duration = 1200.milliseconds
    val HintTime: Duration = 4.seconds
}

/**
 * A tonal button that acts only after the owner holds it for [holdTime]. While the finger is down, a fill slides
 * across the button from start to end; when it completes, [onConfirmed] runs once. A release before then springs the
 * fill back, nudges the button, and calls [onReleasedEarly], where the caller shows a [HoldHint].
 *
 * Accessibility services and keyboards activate the button directly, because a timed hold would lock them out.
 * Dragging off the button or scrolling cancels the hold without a hint.
 */
@Composable
fun HoldToConfirmButton(
    text: String,
    icon: Painter,
    onConfirmed: () -> Unit,
    onReleasedEarly: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = ButtonDefaults.MinHeight,
    holdTime: Duration = HoldToConfirmDefaults.HoldTime,
    enabled: Boolean = true,
    busy: Boolean = false,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    onHoldPhase: (HoldPhase) -> Unit = {},
) {
    val active = enabled && !busy
    val reducedMotion = KamereonTheme.reducedMotion
    val motion = MaterialTheme.motionScheme
    val density = LocalDensity.current
    val nudgeSign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val scope = rememberCoroutineScope()
    val haptics = LocalAppHaptics.current

    val progress = remember { Animatable(0f) }
    val scale = remember { Animatable(1f) }
    val nudge = remember { Animatable(0f) }
    var holding by remember { mutableStateOf(false) }

    val currentActive by rememberUpdatedState(active)
    val currentOnConfirmed by rememberUpdatedState(onConfirmed)
    val currentOnReleasedEarly by rememberUpdatedState(onReleasedEarly)
    val currentOnHoldPhase by rememberUpdatedState(onHoldPhase)

    fun confirm(afterHold: Boolean = false) {
        if (afterHold) {
            haptics.cancelBuildUp()
            haptics.buildUpComplete()
        } else {
            haptics.confirm()
        }
        currentOnHoldPhase(HoldPhase.Confirmed)
        currentOnConfirmed()
        scope.launch { progress.animateTo(0f, motion.defaultSpatialSpec()) }
        if (!reducedMotion) {
            scope.launch { scale.animateTo(1f, motion.fastSpatialSpec(), initialVelocity = FLOURISH_VELOCITY) }
        }
    }

    fun releaseEarly() {
        haptics.reject()
        currentOnHoldPhase(HoldPhase.Cancelled)
        currentOnReleasedEarly()
        if (!reducedMotion) {
            val velocity = with(density) { NUDGE_VELOCITY.toPx() }
            scope.launch { nudge.animateTo(0f, motion.fastSpatialSpec(), initialVelocity = velocity) }
        }
    }

    val gesture = Modifier.pointerInput(interactionSource, holdTime) {
        awaitEachGesture {
            val down = awaitFirstDown()
            if (!currentActive) return@awaitEachGesture
            val press = PressInteraction.Press(down.position)
            interactionSource.tryEmit(press)
            holding = true
            currentOnHoldPhase(HoldPhase.Started)

            var confirmed = false
            val remaining = holdTime * (1f - progress.value).toDouble()
            haptics.startBuildUp(remaining.inWholeMilliseconds)
            val fill = scope.launch {
                progress.animateTo(1f, tween(remaining.inWholeMilliseconds.toInt(), easing = LinearEasing))
                confirmed = true
                holding = false
                confirm(afterHold = true)
            }

            var released = false
            try {
                released = awaitHoldEnd(down)
            } finally {
                holding = false
                interactionSource.tryEmit(
                    if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press),
                )
                if (!confirmed) {
                    haptics.cancelBuildUp()
                    fill.cancel()
                    scope.launch { progress.animateTo(0f, motion.defaultSpatialSpec()) }
                    if (released) releaseEarly() else currentOnHoldPhase(HoldPhase.Cancelled)
                }
            }
        }
    }

    val holdingDescription = stringResource(Res.string.ui_hold_holding)
    val pressed by interactionSource.collectIsPressedAsState()
    val shapes = ButtonDefaults.shapesFor(height)
    val restRadius = shapes.shape.cornerRadius(height)
    val pressedRadius = shapes.pressedShape.cornerRadius(height)
    val radius by animateDpAsState(
        targetValue = if (pressed) pressedRadius else restRadius,
        animationSpec = motion.fastSpatialSpec(),
        label = "holdShape",
    )
    val shape = RoundedCornerShape(radius.coerceAtLeast(0.dp))

    val tonal = ButtonDefaults.filledTonalButtonColors()
    HoldToConfirmButtonLayout(
        text = text,
        icon = icon,
        progress = { progress.value.coerceIn(0f, 1f) },
        shape = shape,
        height = height,
        busy = busy,
        containerColor = if (active) tonal.containerColor else tonal.disabledContainerColor,
        contentColor = if (active) tonal.contentColor else tonal.disabledContentColor,
        fillColor = MaterialTheme.colorScheme.secondary,
        fillContentColor = MaterialTheme.colorScheme.onSecondary,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                translationX = nudgeSign * nudge.value
            }
            .minimumInteractiveComponentSize()
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (holding) stateDescription = holdingDescription
                if (!active) disabled()
                onClick(label = text) {
                    if (currentActive) confirm()
                    currentActive
                }
            }
            .onKeyEvent { event ->
                val activates = event.type == KeyEventType.KeyUp && event.key in ActivationKeys
                if (activates && currentActive) confirm()
                activates
            }
            .then(gesture)
            .focusable(enabled = active, interactionSource = interactionSource),
        indication = Modifier.indication(interactionSource, ripple()),
    )
}

/** The look of [HoldToConfirmButton] at a fixed [progress], from 0 to 1. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HoldToConfirmButtonLayout(
    text: String,
    icon: Painter,
    progress: () -> Float,
    shape: Shape,
    height: Dp,
    busy: Boolean,
    containerColor: Color,
    contentColor: Color,
    fillColor: Color,
    fillContentColor: Color,
    modifier: Modifier = Modifier,
    indication: Modifier = Modifier,
) {
    val padding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = true)
    Box(
        modifier = modifier
            .heightIn(min = height)
            .clip(shape)
            .background(containerColor)
            .then(indication),
        contentAlignment = Alignment.Center,
    ) {
        HoldButtonContent(text, icon, busy, height, contentColor, padding)
        Box(
            modifier = Modifier
                .matchParentSize()
                .clearAndSetSemantics {}
                .drawWithContent {
                    val filled = size.width * progress()
                    if (filled <= 0f) return@drawWithContent
                    val left = if (layoutDirection == LayoutDirection.Rtl) size.width - filled else 0f
                    clipRect(left = left, right = left + filled) {
                        drawRect(fillColor)
                        this@drawWithContent.drawContent()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            HoldButtonContent(text, icon, busy, height, fillContentColor, padding)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HoldButtonContent(
    text: String,
    icon: Painter,
    busy: Boolean,
    height: Dp,
    color: Color,
    padding: PaddingValues,
) {
    Row(
        modifier = Modifier.padding(padding),
        verticalAlignment = Alignment.CenterVertically,
        content = {
            val iconModifier = Modifier.size(ButtonDefaults.iconSizeFor(height))
            if (busy) {
                LoadingIndicator(modifier = iconModifier, color = color)
            } else {
                Icon(painter = icon, contentDescription = null, tint = color, modifier = iconModifier)
            }
            Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(height)))
            HoldButtonLabel(text, height, color)
        },
    )
}

@Composable
private fun RowScope.HoldButtonLabel(text: String, height: Dp, color: Color) {
    Text(
        text = text,
        style = buttonLabelStyle(height),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
    )
}

/**
 * Waits until the pointer lifts, and returns true for a release on the button, or false for a drag off it or a
 * scroll. It reads the Final pass so that it sees the parent's scroll consume the drag. It doesn't measure the
 * distance itself, because a button in a `ButtonGroup` widens when pressed, and that moves the pointer's local
 * position without any finger movement.
 */
private suspend fun AwaitPointerEventScope.awaitHoldEnd(down: PointerInputChange): Boolean {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Final)
        val change = event.changes.firstOrNull { it.id == down.id } ?: return false
        if (change.changedToUpIgnoreConsumed()) return !change.isConsumed
        if (change.isConsumed || change.isOutOfBounds(size, extendedTouchPadding)) return false
    }
}

@Composable
private fun Shape.cornerRadius(height: Dp): Dp {
    val corner = (this as? CornerBasedShape)?.topStart ?: return height / 2
    val density = LocalDensity.current
    return with(density) {
        val px = height.toPx()
        corner.toPx(Size(px * 4, px), density).toDp()
    }
}

/**
 * Holds the text of a [HoldHint]. Show it from a hold button's `onReleasedEarly`; it hides itself after a few seconds.
 */
@Stable
class HoldHintState internal constructor(initialText: String?) {
    var text: String by mutableStateOf(initialText.orEmpty())
        private set
    var visible: Boolean by mutableStateOf(initialText != null)
        private set
    internal var shownCount by mutableIntStateOf(0)
        private set

    fun show(text: String) {
        this.text = text
        visible = true
        shownCount++
    }

    fun dismiss() {
        visible = false
    }
}

@Composable
fun rememberHoldHintState(): HoldHintState = remember { HoldHintState(null) }

/**
 * A short line that teaches the owner to hold a [HoldToConfirmButton] after a tap. Put it directly under the buttons,
 * with no spacing: it brings its own when shown. It's a polite live region, so TalkBack reads it.
 */
@Composable
fun HoldHint(
    state: HoldHintState,
    modifier: Modifier = Modifier,
    visibleFor: Duration = HoldToConfirmDefaults.HintTime,
) {
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val visibility = remember { MutableTransitionState(state.visible) }
    visibility.targetState = state.visible
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(state.shownCount) {
        if (!state.visible) return@LaunchedEffect
        snapshotFlow { visibility.isIdle && visibility.currentState }.first { it }
        requester.bringIntoView()
        delay(visibleFor)
        state.dismiss()
    }
    Box(modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        AnimatedVisibility(
            visibleState = visibility,
            enter = expandVertically(spatial) + fadeIn(fade),
            exit = shrinkVertically(spatial) + fadeOut(fade),
        ) {
            Row(
                modifier = Modifier
                    .bringIntoViewRequester(requester)
                    .padding(start = Space.xs, top = Space.md, end = Space.xs, bottom = Space.sm),
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.sym_info),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = state.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

private val ActivationKeys = setOf(Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter)
private const val FLOURISH_VELOCITY = 1.2f
private val NUDGE_VELOCITY = 320.dp

@Composable
private fun HoldPreviewFrame(content: @Composable () -> Unit) {
    KamereonTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(Space.md)) { content() }
        }
    }
}

@Composable
private fun PreviewLayout(progress: Float) {
    val tonal = ButtonDefaults.filledTonalButtonColors()
    HoldToConfirmButtonLayout(
        text = "Sound horn",
        icon = painterResource(Res.drawable.sym_campaign),
        progress = { progress },
        shape = ButtonDefaults.shape,
        height = ButtonDefaults.MinHeight,
        busy = false,
        containerColor = tonal.containerColor,
        contentColor = tonal.contentColor,
        fillColor = MaterialTheme.colorScheme.secondary,
        fillContentColor = MaterialTheme.colorScheme.onSecondary,
        modifier = Modifier.width(200.dp),
    )
}

@Preview(name = "Resting", widthDp = 280)
@Composable
private fun HoldToConfirmRestingPreview() {
    HoldPreviewFrame {
        HoldToConfirmButton(
            text = "Sound horn",
            icon = painterResource(Res.drawable.sym_campaign),
            onConfirmed = {},
            onReleasedEarly = {},
        )
    }
}

@Preview(name = "Mid-hold", widthDp = 280)
@Composable
private fun HoldToConfirmMidHoldPreview() {
    HoldPreviewFrame { PreviewLayout(progress = 0.45f) }
}

@Preview(name = "Hint shown", widthDp = 280)
@Composable
private fun HoldToConfirmHintPreview() {
    HoldPreviewFrame {
        PreviewLayout(progress = 0f)
        HoldHint(state = remember { HoldHintState("Hold to sound the horn") })
    }
}
