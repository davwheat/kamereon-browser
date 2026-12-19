package dev.davwheat.kamereonbrowser.car.impl

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.model.ApiError
import dev.davwheat.kamereonbrowser.ui.component.StateKind
import dev.davwheat.kamereonbrowser.ui.component.StateMessage
import dev.davwheat.kamereonbrowser.ui.format.failureDetail
import dev.davwheat.kamereonbrowser.ui.R as UiR

@Composable
internal fun CarsFailed(error: ApiError, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    FullScreenState(modifier) {
        StateMessage(
            kind = StateKind.Failed,
            icon = painterResource(UiR.drawable.sym_cloud_off),
            title = stringResource(R.string.car_cars_failed_title),
            body = stringResource(R.string.car_cars_failed_body),
            technicalDetail = failureDetail(error),
            actionLabel = stringResource(R.string.car_try_again),
            onAction = onRetry,
        )
    }
}

@Composable
internal fun NoCars(onCheckAgain: () -> Unit, modifier: Modifier = Modifier) {
    FullScreenState(modifier) {
        StateMessage(
            kind = StateKind.Empty,
            icon = painterResource(UiR.drawable.sym_directions_car),
            title = stringResource(R.string.car_no_cars_title),
            body = stringResource(R.string.car_no_cars_body),
            actionLabel = stringResource(R.string.car_check_again),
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
