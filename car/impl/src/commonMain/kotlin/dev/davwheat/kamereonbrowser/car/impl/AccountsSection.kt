package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.car.impl.resources.Res
import dev.davwheat.kamereonbrowser.car.impl.resources.car_accounts_add
import dev.davwheat.kamereonbrowser.car.impl.resources.car_accounts_add_first
import dev.davwheat.kamereonbrowser.car.impl.resources.car_accounts_cars_failed
import dev.davwheat.kamereonbrowser.car.impl.resources.car_accounts_leave_demo
import dev.davwheat.kamereonbrowser.car.impl.resources.car_accounts_sign_out
import dev.davwheat.kamereonbrowser.car.impl.resources.car_accounts_sign_out_description
import dev.davwheat.kamereonbrowser.car.impl.resources.car_accounts_sign_out_everything
import dev.davwheat.kamereonbrowser.car.impl.resources.car_accounts_title
import dev.davwheat.kamereonbrowser.car.impl.resources.car_demo_body
import dev.davwheat.kamereonbrowser.car.impl.resources.car_demo_chip
import dev.davwheat.kamereonbrowser.car.impl.resources.car_try_again
import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.ui.component.ActionButton
import dev.davwheat.kamereonbrowser.ui.component.ActionStyle
import dev.davwheat.kamereonbrowser.ui.component.StatusChip
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_add
import dev.davwheat.kamereonbrowser.ui.resources.sym_error
import dev.davwheat.kamereonbrowser.ui.resources.sym_logout
import dev.davwheat.kamereonbrowser.ui.resources.sym_person
import dev.davwheat.kamereonbrowser.ui.resources.sym_science
import dev.davwheat.kamereonbrowser.ui.theme.Space
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val MinTouchTarget = 48.dp

/** The signed-in accounts as the cars sheet shows them. */
@Immutable
internal data class AccountsUi(
    val brands: List<Brand> = emptyList(),
    /** The accounts whose own car list didn't load. */
    val failed: Set<Brand> = emptySet(),
) {
    val isDemo: Boolean
        get() = Brand.DEMO in brands

    val showsMakers: Boolean
        get() = brands.size > 1
}

@Immutable
internal data class AccountActions(
    val onSignOut: (Brand) -> Unit = {},
    val onSignOutOfEverything: () -> Unit = {},
    val onAddAccount: () -> Unit = {},
    val onRetryCars: () -> Unit = {},
)

internal val CarUiState.accountsUi: AccountsUi
    get() = AccountsUi(brands = accounts, failed = vehicleListErrors.keys)

internal val CarActions.accountActions: AccountActions
    get() = AccountActions(
        onSignOut = onSignOut,
        onSignOutOfEverything = onSignOutOfEverything,
        onAddAccount = onAddAccount,
        onRetryCars = onRetryCars,
    )

@Composable
internal fun AccountsSection(accounts: AccountsUi, actions: AccountActions, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Text(
            text = stringResource(Res.string.car_accounts_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        if (accounts.isDemo) {
            DemoAccount(actions)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Space.segmentGap)) {
                accounts.brands.forEach { brand ->
                    AccountRow(
                        brand = brand,
                        carsFailed = brand in accounts.failed,
                        onSignOut = { actions.onSignOut(brand) },
                        onRetryCars = actions.onRetryCars,
                    )
                }
            }
            ActionButton(
                text = stringResource(Res.string.car_accounts_add),
                onClick = actions.onAddAccount,
                icon = painterResource(UiRes.drawable.sym_add),
                style = ActionStyle.Tonal,
            )
            if (accounts.brands.size > 1) {
                ActionButton(
                    text = stringResource(Res.string.car_accounts_sign_out_everything),
                    onClick = actions.onSignOutOfEverything,
                    icon = painterResource(UiRes.drawable.sym_logout),
                    style = ActionStyle.Outlined,
                )
            }
        }
    }
}

@Composable
private fun DemoAccount(actions: AccountActions) {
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
    ActionButton(
        text = stringResource(Res.string.car_accounts_add_first),
        onClick = actions.onAddAccount,
        icon = painterResource(UiRes.drawable.sym_add),
        style = ActionStyle.Tonal,
    )
    ActionButton(
        text = stringResource(Res.string.car_accounts_leave_demo),
        onClick = { actions.onSignOut(Brand.DEMO) },
        icon = painterResource(UiRes.drawable.sym_logout),
        style = ActionStyle.Outlined,
    )
}

@Composable
private fun AccountRow(brand: Brand, carsFailed: Boolean, onSignOut: () -> Unit, onRetryCars: () -> Unit) {
    val name = brand.account ?: brand.maker
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = Space.lg, end = Space.sm, top = Space.md, bottom = Space.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Icon(
                painter = painterResource(if (carsFailed) UiRes.drawable.sym_error else UiRes.drawable.sym_person),
                contentDescription = null,
                tint = if (carsFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = brand.maker,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (carsFailed) stringResource(Res.string.car_accounts_cars_failed) else name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (carsFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (carsFailed) {
                    TextButton(onClick = onRetryCars, modifier = Modifier.heightIn(min = MinTouchTarget)) {
                        Text(stringResource(Res.string.car_try_again))
                    }
                }
            }
            val description = stringResource(Res.string.car_accounts_sign_out_description, name)
            TextButton(
                onClick = onSignOut,
                modifier = Modifier
                    .heightIn(min = MinTouchTarget)
                    .semantics { contentDescription = description },
            ) {
                Text(stringResource(Res.string.car_accounts_sign_out))
            }
        }
    }
}
