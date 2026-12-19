package dev.davwheat.kamereonbrowser.car.impl

import dev.davwheat.kamereonbrowser.ui.haptics.LocalAppHaptics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.DistanceUnit
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.ui.component.ActionButton
import dev.davwheat.kamereonbrowser.ui.component.ActionStyle
import dev.davwheat.kamereonbrowser.ui.component.StatusChip
import dev.davwheat.kamereonbrowser.ui.component.buttonLabelStyle
import dev.davwheat.kamereonbrowser.ui.component.groupedListItemColors
import dev.davwheat.kamereonbrowser.ui.theme.KamereonTheme
import dev.davwheat.kamereonbrowser.ui.theme.Space
import kotlinx.coroutines.launch
import dev.davwheat.kamereonbrowser.car.impl.resources.Res
import dev.davwheat.kamereonbrowser.car.impl.resources.car_distance_miles
import dev.davwheat.kamereonbrowser.car.impl.resources.car_sign_out
import dev.davwheat.kamereonbrowser.car.impl.resources.car_sheet_selected
import dev.davwheat.kamereonbrowser.car.impl.resources.car_distance_kilometres
import dev.davwheat.kamereonbrowser.car.impl.resources.car_demo_body
import dev.davwheat.kamereonbrowser.car.impl.resources.car_sheet_title
import dev.davwheat.kamereonbrowser.car.impl.resources.car_sheet_vin
import dev.davwheat.kamereonbrowser.car.impl.resources.car_distance_title
import dev.davwheat.kamereonbrowser.car.impl.resources.car_demo_chip
import dev.davwheat.kamereonbrowser.car.impl.resources.car_rename_action
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_directions_car
import dev.davwheat.kamereonbrowser.ui.resources.sym_science
import dev.davwheat.kamereonbrowser.ui.resources.sym_logout
import dev.davwheat.kamereonbrowser.ui.resources.sym_directions_car_fill1
import dev.davwheat.kamereonbrowser.ui.resources.sym_check
import dev.davwheat.kamereonbrowser.ui.resources.sym_edit

private const val VIN_TAIL_LENGTH = 4
private val MinTouchTarget = 48.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CarsSheet(
    cars: List<Vehicle>,
    selectedVin: String?,
    isDemo: Boolean,
    distanceUnit: DistanceUnit,
    onDistanceUnitChange: (DistanceUnit) -> Unit,
    onRename: (vin: String, name: String?) -> Unit,
    onSelect: (String) -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scope = rememberCoroutineScope()
    val close: (() -> Unit) -> Unit = { then ->
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            then()
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        CarsSheetContent(
            cars = cars,
            selectedVin = selectedVin,
            isDemo = isDemo,
            distanceUnit = distanceUnit,
            onDistanceUnitChange = onDistanceUnitChange,
            onRename = onRename,
            onSelect = { vin -> close { onSelect(vin) } },
            onSignOut = { close(onSignOut) },
        )
    }
}

@Composable
internal fun CarsSheetContent(
    cars: List<Vehicle>,
    selectedVin: String?,
    isDemo: Boolean,
    distanceUnit: DistanceUnit,
    onDistanceUnitChange: (DistanceUnit) -> Unit,
    onRename: (vin: String, name: String?) -> Unit,
    onSelect: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var renamingVin by rememberSaveable { mutableStateOf<String?>(null) }
    cars.firstOrNull { it.vin == renamingVin }?.let { car ->
        RenameCarDialog(
            car = car,
            onRename = { name -> onRename(car.vin, name) },
            onDismiss = { renamingVin = null },
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.screenEdge)
            .padding(bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        Text(text = stringResource(Res.string.car_sheet_title), style = MaterialTheme.typography.titleLarge)

        if (cars.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.segmentGap)) {
                cars.forEachIndexed { index, car ->
                    val selected = car.vin == selectedVin
                    SegmentedListItem(
                        selected = selected,
                        onClick = { onSelect(car.vin) },
                        shapes = ListItemDefaults.segmentedShapes(index = index, count = cars.size),
                        colors = groupedListItemColors(),
                        leadingContent = {
                            Icon(
                                painter = painterResource(
                                    if (selected) UiRes.drawable.sym_directions_car_fill1 else UiRes.drawable.sym_directions_car,
                                ),
                                contentDescription = null,
                            )
                        },
                        trailingContent = if (selected) {
                            {
                                Icon(
                                    painter = painterResource(UiRes.drawable.sym_check),
                                    contentDescription = stringResource(Res.string.car_sheet_selected),
                                )
                            }
                        } else {
                            null
                        },
                        supportingContent = { Text(carDetails(car)) },
                    ) {
                        Text(text = car.displayName, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        cars.firstOrNull { it.vin == selectedVin }?.let { car ->
            ActionButton(
                text = stringResource(Res.string.car_rename_action, car.displayName),
                onClick = { renamingVin = car.vin },
                icon = painterResource(UiRes.drawable.sym_edit),
                style = ActionStyle.Tonal,
            )
        }

        DistanceUnitChoice(selected = distanceUnit, onSelect = onDistanceUnitChange)

        if (isDemo) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                StatusChip(
                    text = stringResource(Res.string.car_demo_chip),
                    icon = painterResource(UiRes.drawable.sym_science),
                )
                Text(
                    text = stringResource(Res.string.car_demo_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(Space.xs))
        ActionButton(
            text = stringResource(Res.string.car_sign_out),
            onClick = onSignOut,
            icon = painterResource(UiRes.drawable.sym_logout),
            style = ActionStyle.Outlined,
        )
    }
}

@Composable
private fun DistanceUnitChoice(selected: DistanceUnit, onSelect: (DistanceUnit) -> Unit) {
    val options = listOf(
        DistanceUnit.KILOMETRES to Res.string.car_distance_kilometres,
        DistanceUnit.MILES to Res.string.car_distance_miles,
    )
    val haptics = LocalAppHaptics.current
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(
            text = stringResource(Res.string.car_distance_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            options.forEachIndexed { index, (unit, label) ->
                ToggleButton(
                    checked = unit == selected,
                    onCheckedChange = {
                        if (it) {
                            haptics.tick()
                            onSelect(unit)
                        }
                    },
                    shapes = if (index == 0) {
                        ButtonGroupDefaults.connectedLeadingButtonShapes()
                    } else {
                        ButtonGroupDefaults.connectedTrailingButtonShapes()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = MinTouchTarget)
                        .semantics { role = Role.RadioButton },
                ) {
                    Text(
                        text = stringResource(label),
                        style = buttonLabelStyle(ButtonDefaults.MinHeight),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun carDetails(car: Vehicle): AnnotatedString {
    val vinStyle = KamereonTheme.type.code.toSpanStyle()
    val vinText = stringResource(Res.string.car_sheet_vin, car.vin.takeLast(VIN_TAIL_LENGTH))
    val plain = listOfNotNull(
        car.modelYear?.takeIf { it.isNotBlank() },
        car.registrationNumber?.takeIf { it.isNotBlank() },
    )
    return buildAnnotatedString {
        plain.forEach {
            append(it)
            append(" · ")
        }
        withStyle(vinStyle) { append(vinText) }
    }
}
