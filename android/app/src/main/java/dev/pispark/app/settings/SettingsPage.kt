package dev.pispark.app.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.pispark.app.BuildConfig
import dev.pispark.app.R
import dev.pispark.app.notify.askBattery
import dev.pispark.app.notify.batteryAllowed
import dev.pispark.app.notify.rememberTurnOn
import dev.pispark.app.notify.stopNotifications
import dev.pispark.app.servers.Notify
import dev.pispark.app.servers.Server
import dev.pispark.app.ui.SectionLabel
import dev.pispark.app.ui.Signal
import dev.pispark.app.ui.SystemBarIcons
import dev.pispark.app.ui.TopBar
import dev.pispark.app.updates.Update
import dev.pispark.app.updates.Updating
import dev.pispark.app.updates.updateLabel

/** The app's own few settings: notifications, the lock, and which version this is (with a newer one when there is). */
@Composable
fun SettingsPage(
    notify: Notify,
    servers: List<Server>,
    onNotify: ((Notify) -> Notify) -> Unit,
    lock: Boolean?,
    onLock: (Boolean) -> Unit,
    update: Update?,
    updating: Updating?,
    onUpdate: (Update) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    SystemBarIcons(MaterialTheme.colorScheme.background)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            TopBar(stringResource(R.string.settings), onBack = onBack)
            Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
                NotifySettings(notify, servers, onNotify)
                lock?.let { on ->
                    Line(onClick = { onLock(!on) }) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.lock_setting), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(R.string.lock_help),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = on, onCheckedChange = onLock)
                    }
                }
                Line(onClick = update?.let { { onUpdate(it) } }) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.version), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            BuildConfig.VERSION_NAME,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    update?.let {
                        Text(
                            updateLabel(it, updating),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

/** Notifications on or off; while on, whether Android may stop the app, what is told, and from which servers. */
@Composable
private fun NotifySettings(
    notify: Notify,
    servers: List<Server>,
    onNotify: ((Notify) -> Notify) -> Unit,
) {
    val context = LocalContext.current
    val turnOn = rememberTurnOn()
    var battery by remember { mutableStateOf(batteryAllowed(context)) }
    LifecycleResumeEffect(Unit) {
        battery = batteryAllowed(context)
        onPauseOrDispose {}
    }
    val toggle: (Boolean) -> Unit = { on ->
        if (on) {
            turnOn()
        } else {
            onNotify { it.copy(on = false) }
            stopNotifications(context)
        }
    }
    Line(onClick = { toggle(!notify.on) }) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.notify_setting), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.notify_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = notify.on, onCheckedChange = toggle)
    }
    if (!notify.on) return
    if (!battery) {
        Line(onClick = { askBattery(context) }) {
            Text(
                stringResource(R.string.notify_battery),
                style = MaterialTheme.typography.bodyMedium,
                color = Signal.waiting,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.notify_battery_allow),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
    SectionLabel(stringResource(R.string.notify_when))
    Toggle(stringResource(R.string.notify_waiting), notify.waiting) { on -> onNotify { it.copy(waiting = on) } }
    Toggle(stringResource(R.string.notify_failed), notify.failed) { on -> onNotify { it.copy(failed = on) } }
    Toggle(stringResource(R.string.notify_finished), notify.finished) { on -> onNotify { it.copy(finished = on) } }
    if (servers.size > 1) {
        SectionLabel(stringResource(R.string.notify_servers))
        servers.forEach { server ->
            Toggle(server.name, server.id !in notify.off) { on ->
                onNotify { it.copy(off = if (on) it.off - server.id else it.off + server.id) }
            }
        }
    }
}

@Composable
private fun Toggle(
    text: String,
    on: Boolean,
    onChange: (Boolean) -> Unit,
) = Line(onClick = { onChange(!on) }) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    Switch(checked = on, onCheckedChange = onChange)
}

@Composable
private fun Line(
    onClick: (() -> Unit)?,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        HorizontalDivider(Modifier.align(Alignment.BottomStart), color = MaterialTheme.colorScheme.outlineVariant)
    }
}
