package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import dev.davwheat.kamereonbrowser.ui.component.HoldToConfirmButton
import dev.davwheat.kamereonbrowser.ui.component.buttonLabelStyle
import dev.davwheat.kamereonbrowser.ui.theme.Space

/** A labelled tonal button that can sit in a [ButtonGroup] and take part in its press animation. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GroupButton(
    text: String,
    icon: Painter,
    onClick: () -> Unit,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    height: Dp = ButtonDefaults.MinHeight,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapesFor(height),
        modifier = modifier.heightIn(min = height),
        enabled = enabled && !busy,
        contentPadding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = true),
        interactionSource = interactionSource,
    ) {
        val iconModifier = Modifier.size(ButtonDefaults.iconSizeFor(height))
        if (busy) {
            LoadingIndicator(modifier = iconModifier, color = LocalContentColor.current)
        } else {
            Icon(painter = icon, contentDescription = null, modifier = iconModifier)
        }
        Spacer(Modifier.size(ButtonDefaults.iconSpacingFor(height)))
        Text(
            text = text,
            style = buttonLabelStyle(height),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** With [onReleasedEarly], the item is a [HoldToConfirmButton] and [onClick] runs only after a full hold. */
internal class GroupItem(
    val label: String,
    val icon: Painter,
    val onClick: () -> Unit,
    val busy: Boolean = false,
    val onReleasedEarly: (() -> Unit)? = null,
)

@Composable
private fun GroupItemButton(
    item: GroupItem,
    interactionSource: MutableInteractionSource,
    height: Dp,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val onReleasedEarly = item.onReleasedEarly
    if (onReleasedEarly != null) {
        HoldToConfirmButton(
            text = item.label,
            icon = item.icon,
            onConfirmed = item.onClick,
            onReleasedEarly = onReleasedEarly,
            interactionSource = interactionSource,
            height = height,
            enabled = enabled,
            busy = item.busy,
            modifier = modifier,
        )
    } else {
        GroupButton(
            text = item.label,
            icon = item.icon,
            onClick = item.onClick,
            interactionSource = interactionSource,
            height = height,
            enabled = enabled,
            busy = item.busy,
            modifier = modifier,
        )
    }
}

/**
 * Equal-weight labelled actions in a [ButtonGroup]. When [stacked], for narrow windows or large text, they become a
 * column of full-width buttons so that no label is cut off.
 */
@Composable
internal fun ActionGroup(
    items: List<GroupItem>,
    stacked: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = ButtonDefaults.MinHeight,
    enabled: Boolean = true,
) {
    if (stacked) {
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            items.forEach { item ->
                GroupItemButton(
                    item = item,
                    interactionSource = remember { MutableInteractionSource() },
                    height = height,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        return
    }
    ButtonGroup(
        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
        modifier = modifier.fillMaxWidth(),
    ) {
        items.forEach { item ->
            customItem(
                buttonGroupContent = {
                    val interactionSource = remember { MutableInteractionSource() }
                    GroupItemButton(
                        item = item,
                        interactionSource = interactionSource,
                        height = height,
                        enabled = enabled,
                        modifier = Modifier.weight(1f).animateWidth(interactionSource),
                    )
                },
                menuContent = { menuState ->
                    DropdownMenuItem(
                        text = { Text(item.label) },
                        leadingIcon = { Icon(painter = item.icon, contentDescription = null) },
                        enabled = enabled,
                        onClick = {
                            menuState.dismiss()
                            item.onClick()
                        },
                    )
                },
            )
        }
    }
}
