package dev.pispark.app.servers

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.pispark.app.R
import dev.pispark.app.notify.rememberTurnOn
import dev.pispark.app.ui.IconAction
import dev.pispark.app.ui.Mark
import dev.pispark.app.ui.SectionLabel
import dev.pispark.app.ui.Signal
import dev.pispark.app.ui.SystemBarIcons
import dev.pispark.app.updates.Update
import dev.pispark.app.updates.Updating
import dev.pispark.app.updates.updateLabel
import dev.pispark.app.web.NowLine
import dev.pispark.app.web.forgetOrigin

/** Home's three tabs, as Android's own bottom bar: what is happening, the apps, the servers. */
private enum class Tab(
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
) {
    Now(R.string.tab_now, R.drawable.ic_now),
    Apps(R.string.tab_apps, R.drawable.ic_apps),
    Servers(R.string.servers_label, R.drawable.ic_server),
}

/**
 * Home, across every server: Now (what wants the person, what is at work, what is new), Apps (every app,
 * one grid) and Servers (each server, how it stands; a long-press for its sheet). Settings is a quiet icon up top.
 */
@Composable
fun Home(
    servers: List<Server>,
    states: Map<String, ServerState>,
    update: Update?,
    updating: Updating?,
    onOpen: (Server, route: String?) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onUpdate: (Update) -> Unit,
    store: Store,
    offer: Boolean,
    notify: Notify,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.Now) }
    var acting by remember { mutableStateOf<Server?>(null) }
    val turnOn = rememberTurnOn()
    var renaming by remember { mutableStateOf<Server?>(null) }
    var removing by remember { mutableStateOf<Server?>(null) }
    val now = combinedNow(servers, states)

    SystemBarIcons(MaterialTheme.colorScheme.background)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(tab.label), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                if (tab == Tab.Servers) IconAction(R.drawable.ic_plus, stringResource(R.string.add_server), onAdd)
                IconAction(R.drawable.ic_settings, stringResource(R.string.settings), onSettings)
            }
            Box(Modifier.weight(1f)) {
                when (tab) {
                    Tab.Now -> {
                        NowTab(now, onOpen) {
                            if (offer) item { NotifyOffer(onOn = turnOn, onLater = { store.setNotify { it.copy(offered = true) } }) }
                        }
                    }

                    Tab.Apps -> {
                        AppsTab(allApps(servers, states), servers, onOpen) {}
                    }

                    Tab.Servers -> {
                        LazyColumn(Modifier.padding(horizontal = 20.dp)) {
                            item { Spacer(Modifier.size(8.dp)) }
                            items(servers, key = { it.id }) { server ->
                                ServerRow(
                                    server,
                                    state = states[server.id],
                                    muted = notify.on && server.id in notify.off,
                                    last = server == servers.last(),
                                    onOpen = { onOpen(server, null) },
                                    onUpdate = { onOpen(server, ServerPage.ABOUT) },
                                    onActions = { acting = server },
                                )
                            }
                        }
                    }
                }
            }
            update?.let {
                TextButton(onClick = { onUpdate(it) }, modifier = Modifier.align(Alignment.End).padding(end = 8.dp)) {
                    Text(updateLabel(it, updating), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            NavigationBar {
                Tab.entries.forEach { each ->
                    // Only Now carries a count: how many things want the person, on every server.
                    val count = if (each == Tab.Now) now.needs.size else 0
                    NavigationBarItem(
                        selected = tab == each,
                        onClick = { tab = each },
                        icon = {
                            BadgedBox(badge = {
                                if (count >
                                    0
                                ) {
                                    Badge(
                                        containerColor = Signal.waiting,
                                        contentColor = MaterialTheme.colorScheme.surface,
                                    ) { Text(count.toString()) }
                                }
                            }) {
                                Icon(painterResource(each.icon), null, modifier = Modifier.size(22.dp))
                            }
                        },
                        label = { Text(stringResource(each.label)) },
                    )
                }
            }
        }
    }

    acting?.let { server ->
        ServerActions(
            server,
            state = states[server.id],
            muted = if (notify.on) server.id in notify.off else null,
            onPage = { route -> onOpen(server, route) },
            onMute = { mute -> store.setNotify { it.copy(off = if (mute) it.off + server.id else it.off - server.id) } },
            onRename = { renaming = server },
            onRemove = { removing = server },
            onDismiss = { acting = null },
        )
    }
    renaming?.let { server ->
        NameDialog(server.name, onSave = {
            store.rename(server.id, it)
            renaming = null
        }, onDismiss = { renaming = null })
    }
    removing?.let { server ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.server_remove_title, server.name)) },
            text = { Text(stringResource(R.string.server_remove_body)) },
            confirmButton = {
                TextButton(onClick = {
                    store.remove(server.id)
                    forgetOrigin(server.origin)
                    removing = null
                }) { Text(stringResource(R.string.server_remove)) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServerRow(
    server: Server,
    state: ServerState?,
    muted: Boolean,
    last: Boolean,
    onOpen: () -> Unit,
    onUpdate: () -> Unit,
    onActions: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val (words, color) = describe(state)
    val known = state as? ServerState.Known
    val more = stringResource(R.string.server_more)
    val unreachable = state == ServerState.Unreachable
    // What it runs, small and muted after how it stands, so different versions are easy to spot.
    val after =
        listOfNotNull(
            known?.version?.takeIf { it.isNotEmpty() },
            stringResource(R.string.server_muted).takeIf { muted },
        )
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .combinedClickable(onClick = onOpen, onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onActions()
                })
                // A long-press isn't the only way: screen readers offer the same actions.
                .semantics { customActions = listOf(CustomAccessibilityAction(more) { onActions().let { true } }) }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ServerGlyph(server, dim = unreachable)
            Column(Modifier.weight(1f)) {
                Text(
                    server.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (unreachable) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row {
                    Text(
                        words,
                        style = MaterialTheme.typography.bodySmall,
                        color = color ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (after.isNotEmpty()) {
                        Text(
                            after.joinToString(" · ", prefix = " · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                            maxLines = 1,
                        )
                    }
                }
            }
            known?.update?.let {
                TextButton(onClick = onUpdate) { Text(stringResource(R.string.server_update_short)) }
            }
        }
        if (!last) HorizontalDivider(Modifier.align(Alignment.BottomStart), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun NameDialog(
    current: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.server_rename)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.server_name)) },
                singleLine = true,
            )
        },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Asked once, where it matters: whether to be told when a session needs the person. Settings keep it after. */
@Composable
private fun NotifyOffer(
    onOn: () -> Unit,
    onLater: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.notify_offer),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onOn) { Text(stringResource(R.string.notify_offer_on)) }
        TextButton(onClick = onLater) {
            Text(stringResource(R.string.notify_offer_later), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
