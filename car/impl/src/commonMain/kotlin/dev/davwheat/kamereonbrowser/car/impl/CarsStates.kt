package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.ui.component.StateKind
import dev.davwheat.kamereonbrowser.ui.component.StateMessage
import dev.davwheat.kamereonbrowser.ui.format.failureDetail
import dev.davwheat.kamereonbrowser.car.impl.resources.Res
import dev.davwheat.kamereonbrowser.car.impl.resources.car_no_cars_body
import dev.davwheat.kamereonbrowser.car.impl.resources.car_no_cars_body_generic
import dev.davwheat.kamereonbrowser.car.impl.resources.car_cars_failed_body
import dev.davwheat.kamereonbrowser.car.impl.resources.car_cars_failed_title
import dev.davwheat.kamereonbrowser.car.impl.resources.car_check_again
import dev.davwheat.kamereonbrowser.car.impl.resources.car_try_again
import dev.davwheat.kamereonbrowser.car.impl.resources.car_no_cars_title
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_directions_car
import dev.davwheat.kamereonbrowser.ui.resources.sym_cloud_off

@Composable
internal fun CarsFailed(error: ApiError, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    FullScreenState(modifier) {
        StateMessage(
            kind = StateKind.Failed,
            icon = painterResource(UiRes.drawable.sym_cloud_off),
            title = stringResource(Res.string.car_cars_failed_title),
            body = stringResource(Res.string.car_cars_failed_body),
            technicalDetail = failureDetail(error),
            actionLabel = stringResource(Res.string.car_try_again),
            onAction = onRetry,
        )
    }
}

@Composable
internal fun NoCars(accountName: String?, onCheckAgain: () -> Unit, modifier: Modifier = Modifier) {
    FullScreenState(modifier) {
        StateMessage(
            kind = StateKind.Empty,
            icon = painterResource(UiRes.drawable.sym_directions_car),
            title = stringResource(Res.string.car_no_cars_title),
            body = if (accountName != null) {
                stringResource(Res.string.car_no_cars_body, accountName)
            } else {
                stringResource(Res.string.car_no_cars_body_generic)
            },
            actionLabel = stringResource(Res.string.car_check_again),
            onAction = onCheckAgain,
        )
    }
}

@Composable
private fun FullScreenState(modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier.verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.widthIn(max = 640.dp)) { content() }
    }
}
