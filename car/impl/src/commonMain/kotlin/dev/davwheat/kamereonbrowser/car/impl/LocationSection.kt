package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.HornLightsTarget
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.VehicleLocation
import dev.davwheat.kamereonbrowser.ui.component.ActionButton
import dev.davwheat.kamereonbrowser.ui.component.ActionStyle
import dev.davwheat.kamereonbrowser.ui.component.CommandStatus
import dev.davwheat.kamereonbrowser.ui.component.HoldHint
import dev.davwheat.kamereonbrowser.ui.component.ProblemNote
import dev.davwheat.kamereonbrowser.ui.component.SectionHeader
import dev.davwheat.kamereonbrowser.ui.component.SectionLoading
import dev.davwheat.kamereonbrowser.ui.component.ShapeBadge
import dev.davwheat.kamereonbrowser.ui.component.StateKind
import dev.davwheat.kamereonbrowser.ui.component.StateMessage
import dev.davwheat.kamereonbrowser.ui.component.UnsupportedTile
import dev.davwheat.kamereonbrowser.ui.component.rememberHoldHintState
import dev.davwheat.kamereonbrowser.ui.format.failureDetail
import dev.davwheat.kamereonbrowser.ui.format.updatedText
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import dev.davwheat.kamereonbrowser.ui.theme.StateShapes
import kotlin.time.Instant
import dev.davwheat.kamereonbrowser.car.impl.resources.Res
import dev.davwheat.kamereonbrowser.car.impl.resources.car_location_empty_body
import dev.davwheat.kamereonbrowser.car.impl.resources.car_location_empty_body_no_ask
import dev.davwheat.kamereonbrowser.car.impl.resources.car_location_header
import dev.davwheat.kamereonbrowser.car.impl.resources.car_find_header
import dev.davwheat.kamereonbrowser.car.impl.resources.car_find_caption
import dev.davwheat.kamereonbrowser.car.impl.resources.car_sound_horn_hint
import dev.davwheat.kamereonbrowser.car.impl.resources.car_loading_location
import dev.davwheat.kamereonbrowser.car.impl.resources.car_location_failed_body
import dev.davwheat.kamereonbrowser.car.impl.resources.car_location_last_known
import dev.davwheat.kamereonbrowser.car.impl.resources.car_location_open_maps
import dev.davwheat.kamereonbrowser.car.impl.resources.car_flash_lights
import dev.davwheat.kamereonbrowser.car.impl.resources.car_sound_horn
import dev.davwheat.kamereonbrowser.car.impl.resources.car_location_ask
import dev.davwheat.kamereonbrowser.car.impl.resources.car_location_failed_title
import dev.davwheat.kamereonbrowser.car.impl.resources.car_flash_lights_hint
import dev.davwheat.kamereonbrowser.car.impl.resources.car_location_stale
import dev.davwheat.kamereonbrowser.car.impl.resources.car_location_empty_title
import dev.davwheat.kamereonbrowser.car.impl.resources.car_try_again
import dev.davwheat.kamereonbrowser.car.impl.resources.car_location_wake_warning
import dev.davwheat.kamereonbrowser.car.impl.resources.car_location_unsupported
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_map
import dev.davwheat.kamereonbrowser.ui.resources.sym_my_location
import dev.davwheat.kamereonbrowser.ui.resources.sym_cloud_off
import dev.davwheat.kamereonbrowser.ui.resources.sym_lightbulb
import dev.davwheat.kamereonbrowser.ui.resources.sym_campaign
import dev.davwheat.kamereonbrowser.ui.resources.sym_location_on
import dev.davwheat.kamereonbrowser.ui.resources.sym_location_on_fill1

@Composable
internal fun LocationSection(
    location: Loadable<VehicleLocation>,
    locate: CommandProgress?,
    now: Instant,
    onOpenMaps: (VehicleLocation) -> Unit,
    /** Null when the car can't be asked for its position. */
    onAskForPosition: (() -> Unit)?,
    onRetry: () -> Unit,
    onCheckAgain: () -> Unit,
    onDismissLocate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        SectionHeader(stringResource(Res.string.car_location_header))
        when (location) {
            Loadable.Idle, Loadable.Loading -> SectionLoading(
                description = stringResource(Res.string.car_loading_location),
                contentPadding = PaddingValues(Space.lg),
            )
            is Loadable.Ready -> PositionCard(location.value, now, onOpenMaps) {
                onAskForPosition?.let { AskForPosition(locate, ActionStyle.Outlined, it, onDismissLocate) }
            }
            is Loadable.Failed if location.stale != null -> {
                PositionCard(checkNotNull(location.stale), now, onOpenMaps) {
                    onAskForPosition?.let { AskForPosition(locate, ActionStyle.Outlined, it, onDismissLocate) }
                }
                ProblemNote(
                    label = stringResource(Res.string.car_location_stale),
                    error = location.error,
                    horizontalAlignment = Alignment.CenterHorizontally,
                )
            }
            is Loadable.Failed -> StateMessage(
                kind = StateKind.Failed,
                icon = painterResource(UiRes.drawable.sym_cloud_off),
                title = stringResource(Res.string.car_location_failed_title),
                body = stringResource(Res.string.car_location_failed_body),
                technicalDetail = failureDetail(location.error),
                actionLabel = stringResource(Res.string.car_try_again),
                onAction = onRetry,
            )
            is Loadable.Empty -> {
                StateMessage(
                    kind = StateKind.Empty,
                    icon = painterResource(UiRes.drawable.sym_location_on),
                    title = stringResource(Res.string.car_location_empty_title),
                    body = stringResource(
                        if (onAskForPosition != null) Res.string.car_location_empty_body else Res.string.car_location_empty_body_no_ask,
                    ),
                )
                onAskForPosition?.let { ask ->
                    QuietGroup {
                        AskForPosition(locate, ActionStyle.Tonal, ask, onDismissLocate)
                    }
                }
            }
            is Loadable.Unsupported -> UnsupportedTile(
                title = stringResource(Res.string.car_location_unsupported),
                onCheckAgain = onCheckAgain,
            )
        }
    }
}

@Composable
private fun QuietGroup(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(modifier = Modifier.padding(Space.lg)) { content() }
    }
}

/** The last known position, with [askForPosition] under a spacing break so that its warning and button read as one. */
@Composable
private fun PositionCard(
    location: VehicleLocation,
    now: Instant,
    onOpenMaps: (VehicleLocation) -> Unit,
    askForPosition: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(modifier = Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ShapeBadge(
                    polygon = StateShapes.Located,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        painter = painterResource(UiRes.drawable.sym_location_on_fill1),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.size(Space.md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(Res.string.car_location_last_known),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    location.updatedAt?.let {
                        Text(
                            text = updatedText(it, now),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Text(
                text = formatCoordinates(location.latitude, location.longitude),
                style = KamereonTheme.type.code,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ActionButton(
                text = stringResource(Res.string.car_location_open_maps),
                onClick = { onOpenMaps(location) },
                icon = painterResource(UiRes.drawable.sym_map),
                style = ActionStyle.Tonal,
            )
            askForPosition()
        }
    }
}

@Composable
private fun AskForPosition(
    progress: CommandProgress?,
    style: ActionStyle,
    onAsk: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(modifier = Modifier.padding(top = Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(
            text = stringResource(Res.string.car_location_wake_warning),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ActionButton(
            text = stringResource(Res.string.car_location_ask),
            onClick = onAsk,
            icon = painterResource(UiRes.drawable.sym_my_location),
            style = style,
            busy = progress.isBusy,
        )
        CommandStatus(progress = progress, onDismiss = onDismiss)
    }
}

@Composable
internal fun FindCarSection(
    targets: Set<HornLightsTarget>,
    hornLights: CommandProgress?,
    target: HornLightsTarget?,
    onSend: (HornLightsTarget) -> Unit,
    onDismiss: () -> Unit,
    stacked: Boolean,
    modifier: Modifier = Modifier,
) {
    val busy = hornLights.isBusy
    val hint = rememberHoldHintState()
    val items = listOf(
        FindAction(HornLightsTarget.LIGHTS, Res.string.car_flash_lights, Res.string.car_flash_lights_hint, UiRes.drawable.sym_lightbulb),
        FindAction(HornLightsTarget.HORN, Res.string.car_sound_horn, Res.string.car_sound_horn_hint, UiRes.drawable.sym_campaign),
    ).filter { it.target in targets }.map { action ->
        val hintText = stringResource(action.hint)
        GroupItem(
            label = stringResource(action.label),
            icon = painterResource(action.icon),
            onClick = {
                hint.dismiss()
                onSend(action.target)
            },
            busy = busy && target == action.target,
            onReleasedEarly = { hint.show(hintText) },
        )
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
        SectionHeader(stringResource(Res.string.car_find_header))
        Text(
            text = stringResource(Res.string.car_find_caption),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Space.xs),
        )
        Column {
            ActionGroup(items = items, stacked = stacked, enabled = !busy)
            HoldHint(state = hint)
        }
        CommandStatus(progress = hornLights, onDismiss = onDismiss)
    }
}

private class FindAction(
    val target: HornLightsTarget,
    val label: StringResource,
    val hint: StringResource,
    val icon: DrawableResource,
)
