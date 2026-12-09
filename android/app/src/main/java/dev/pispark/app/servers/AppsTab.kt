package dev.pispark.app.servers

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.svg.SvgDecoder
import coil3.toBitmap
import dev.pispark.app.R
import dev.pispark.app.ui.AgentIcon
import dev.pispark.app.ui.Shortcut
import dev.pispark.app.ui.Signal
import dev.pispark.app.ui.fetchIcon
import dev.pispark.app.ui.openIntent
import kotlinx.coroutines.launch

/** An app and the server it is on. */
data class ServerApp(
    val server: Server,
    val app: HostApp,
)

/** Every server's apps, in the servers' order, from what each last said. */
fun allApps(
    servers: List<Server>,
    states: Map<String, ServerState>,
): List<ServerApp> =
    servers.flatMap { server ->
        (states[server.id] as? ServerState.Known)?.apps.orEmpty().map { ServerApp(server, it) }
    }

/** Apps, from every server, in one grid; chips narrow it to one server. A long press pins one to the home screen. */
@Composable
fun AppsTab(
    apps: List<ServerApp>,
    servers: List<Server>,
    onOpen: (Server, String?) -> Unit,
    top: LazyGridScope.() -> Unit,
) {
    var only by rememberSaveable { mutableStateOf<String?>(null) }
    val withApps = servers.filter { server -> apps.any { it.server.id == server.id } }
    val shown = apps.filter { only == null || it.server.id == only }
    LazyVerticalGrid(GridCells.Fixed(4), Modifier.padding(horizontal = 12.dp)) {
        top()
        if (withApps.size > 1) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(selected = only == null, onClick = { only = null }, label = { Text(stringResource(R.string.apps_all)) })
                    withApps.forEach { server ->
                        FilterChip(selected = only == server.id, onClick = { only = server.id }, label = { Text(server.name) })
                    }
                }
            }
        }
        items(shown, key = { "${it.server.id}:${it.app.id}" }) { AppCell(it, onOpen = { onOpen(it.server, it.app.route) }) }
        if (shown.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.apps_none),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 24.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppCell(
    item: ServerApp,
    onOpen: () -> Unit,
) {
    val (server, app) = item
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    val pin = stringResource(R.string.app_pin)
    Box {
        Column(
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onOpen, onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    menu = true
                })
                .semantics { customActions = listOf(CustomAccessibilityAction(pin) { true.also { menu = true } }) }
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                AgentIcon(server.origin, app.icon, app.name, 56.dp)
                Mark(app, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp))
            }
            Text(
                app.name,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp),
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(pin) }, onClick = {
                menu = false
                scope.launch { pinApp(context, server, app) }
            })
        }
    }
}

/** On an app's corner: that it needs you, else how many notes are new. Only these take colour. */
@Composable
private fun Mark(
    app: HostApp,
    modifier: Modifier,
) {
    when {
        app.state == "needs-you" -> {
            Box(modifier.size(12.dp).background(Signal.waiting, CircleShape))
        }

        app.state == "failed" -> {
            Box(modifier.size(12.dp).background(Signal.failed, CircleShape))
        }

        app.count > 0 -> {
            Box(
                modifier.defaultMinSize(18.dp, 18.dp).background(Signal.waiting, CircleShape).padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (app.count > 99) "99+" else app.count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.surface,
                )
            }
        }
    }
}

/** Asks Android to pin an app to the home screen, with its own icon when it has one. */
private suspend fun pinApp(
    context: Context,
    server: Server,
    app: HostApp,
) {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return
    val bytes = app.icon?.let { fetchIcon(server.origin, it) }
    val bitmap =
        bytes?.let {
            val request =
                ImageRequest
                    .Builder(context)
                    .data(it)
                    .decoderFactory(SvgDecoder.Factory())
                    .size(192)
                    .build()
            (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap()
        }
    val shortcut =
        ShortcutInfoCompat
            .Builder(context, "app:${server.id}:${app.id}")
            .setShortLabel(app.name.take(24))
            .setIcon(
                bitmap?.let { IconCompat.createWithAdaptiveBitmap(it) }
                    ?: IconCompat.createWithResource(context, R.drawable.shortcut_server),
            ).setIntent(openIntent(context, Shortcut(server.id, app.route)))
            .build()
    ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
}
