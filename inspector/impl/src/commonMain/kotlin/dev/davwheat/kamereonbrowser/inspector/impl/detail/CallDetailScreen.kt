package dev.davwheat.kamereonbrowser.inspector.impl.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import dev.davwheat.kamereonbrowser.data.model.ApiCall
import dev.davwheat.kamereonbrowser.inspector.impl.endpointHint
import dev.davwheat.kamereonbrowser.inspector.impl.resources.Res
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_back
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_call_fallback_title
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_copied
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_copy
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_detail_subtitle
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_detail_subtitle_no_status
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_gone_body
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_gone_title
import dev.davwheat.kamereonbrowser.inspector.impl.resources.inspector_label_body
import dev.davwheat.kamereonbrowser.ui.component.SectionHeader
import dev.davwheat.kamereonbrowser.ui.component.StateKind
import dev.davwheat.kamereonbrowser.ui.component.StateMessage
import dev.davwheat.kamereonbrowser.ui.resources.Res as UiRes
import dev.davwheat.kamereonbrowser.ui.resources.sym_arrow_back
import dev.davwheat.kamereonbrowser.ui.resources.sym_content_copy
import dev.davwheat.kamereonbrowser.ui.resources.sym_data_object
import dev.davwheat.kamereonbrowser.ui.resources.sym_warning_fill1
import dev.davwheat.kamereonbrowser.ui.theme.Space
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val ContentMaxWidth = 640.dp

@Composable
internal fun CallDetailScreen(call: ApiCall?, onBack: () -> Unit) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val snackbarHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val copiedMessage = stringResource(Res.string.inspector_copied)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(snackbarHost) },
        topBar = {
            DetailAppBar(
                call = call,
                onBack = onBack,
                onCopy = {
                    val copied = call ?: return@DetailAppBar
                    scope.launch {
                        clipboard.setClipEntry(plainTextClipEntry(copied.toPlainText()))
                        snackbarHost.showSnackbar(copiedMessage)
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        if (call == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                StateMessage(
                    kind = StateKind.Empty,
                    icon = painterResource(UiRes.drawable.sym_data_object),
                    title = stringResource(Res.string.inspector_gone_title),
                    body = stringResource(Res.string.inspector_gone_body),
                    actionLabel = stringResource(Res.string.inspector_back),
                    onAction = onBack,
                    modifier = Modifier.widthIn(max = ContentMaxWidth),
                )
            }
        } else {
            CallDetailContent(call = call, innerPadding = innerPadding)
        }
    }
}

@Composable
private fun CallDetailContent(call: ApiCall, innerPadding: PaddingValues) {
    val lines = rememberResponseLines(call.responseBody)
    val lineWidth = rememberLineWidth(lines)
    val horizontalScroll = rememberScrollState()

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        SelectionContainer(modifier = Modifier.widthIn(max = ContentMaxWidth)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Space.screenEdge,
                    end = Space.screenEdge,
                    top = innerPadding.calculateTopPadding() + Space.sm,
                    bottom = innerPadding.calculateBottomPadding() + Space.groupGap,
                ),
            ) {
                item(key = "summary") { SummaryGroup(call) }
                call.failure?.let { failure ->
                    item(key = "failure") { FailureNote(failure, Modifier.padding(top = Space.sm)) }
                }
                item(key = "response-header") {
                    SectionHeader(
                        title = stringResource(Res.string.inspector_label_body),
                        modifier = Modifier.padding(top = Space.sm + Space.lg, bottom = Space.sm),
                    )
                }
                if (call.responseBody == null) {
                    emptyResponse()
                } else {
                    responseBlock(lines = lines, lineWidth = lineWidth, scrollState = horizontalScroll)
                }
            }
        }
    }
}

@Composable
private fun DetailAppBar(
    call: ApiCall?,
    onBack: () -> Unit,
    onCopy: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val title = call?.endpointHint()?.let { stringResource(it) } ?: stringResource(Res.string.inspector_call_fallback_title)
    val subtitle = call?.let {
        val status = it.status
        if (status == null) {
            stringResource(Res.string.inspector_detail_subtitle_no_status, it.method)
        } else {
            stringResource(Res.string.inspector_detail_subtitle, it.method, status.toString())
        }
    }
    val navigationIcon: @Composable () -> Unit = {
        IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
            Icon(
                painter = painterResource(UiRes.drawable.sym_arrow_back),
                contentDescription = stringResource(Res.string.inspector_back),
            )
        }
    }
    val actions: @Composable RowScope.() -> Unit = {
        if (call != null) {
            TextButton(onClick = onCopy) {
                Icon(
                    painter = painterResource(UiRes.drawable.sym_content_copy),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(Space.sm))
                Text(stringResource(Res.string.inspector_copy))
            }
        }
    }

    if (subtitle != null) {
        TopAppBar(
            title = { Text(title) },
            subtitle = { Text(subtitle) },
            navigationIcon = navigationIcon,
            actions = actions,
            scrollBehavior = scrollBehavior,
        )
    } else {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = navigationIcon,
            actions = actions,
            scrollBehavior = scrollBehavior,
        )
    }
}

@Composable
private fun FailureNote(failure: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Row(
            modifier = Modifier.padding(Space.lg),
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Icon(
                painter = painterResource(UiRes.drawable.sym_warning_fill1),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Text(text = failure, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
