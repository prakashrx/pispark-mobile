package dev.pispark.app.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
import dev.pispark.app.ui.SectionLabel
import dev.pispark.app.ui.SystemBarIcons
import dev.pispark.app.ui.TopBar
import dev.pispark.app.updates.Update

/**
 * The app's own few settings, in Android's sections: notifications, the lock, and About at the foot (which
 * version, and a newer one when there is).
 */
@Composable
fun SettingsPage(
    notify: Notify,
    onNotify: ((Notify) -> Notify) -> Unit,
    lock: Boolean?,
    onLock: (Boolean) -> Unit,
    update: Update?,
    onAbout: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    SystemBarIcons(MaterialTheme.colorScheme.background)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            TopBar(stringResource(R.string.settings), onBack = onBack)
            Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
                SectionLabel(stringResource(R.string.notify_setting))
                NotifySettings(notify, onNotify)
                lock?.let { on ->
                    SectionLabel(stringResource(R.string.security))
                    SwitchRow(stringResource(R.string.lock_setting), on, onLock, R.drawable.ic_lock, stringResource(R.string.lock_help))
                }
                HorizontalDivider(Modifier.padding(top = 16.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SettingRow(
                    stringResource(R.string.about),
                    R.drawable.ic_info,
                    detail =
                        update?.let { stringResource(R.string.about_update_ready, BuildConfig.VERSION_NAME) }
                            ?: BuildConfig.VERSION_NAME,
                    detailColor = if (update != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onAbout,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_chevron),
                        null,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/** Notifications on or off; while on, whether Android may stop the app, and what is told. A server is muted from its own long press on Home. */
@Composable
private fun NotifySettings(
    notify: Notify,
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
    SwitchRow(stringResource(R.string.notify_setting), notify.on, toggle, R.drawable.ic_bell, stringResource(R.string.notify_help))
    if (!notify.on) return
    // Asked for where it matters, in a quiet line; gone once allowed.
    if (!battery) {
        Row(
            Modifier.fillMaxWidth().clickable { askBattery(context) }.padding(start = TEXT_START, top = 2.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.notify_battery),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    SwitchRow(stringResource(R.string.notify_waiting), notify.waiting, { on -> onNotify { it.copy(waiting = on) } })
    SwitchRow(stringResource(R.string.notify_failed), notify.failed, { on -> onNotify { it.copy(failed = on) } })
    SwitchRow(stringResource(R.string.notify_finished), notify.finished, { on -> onNotify { it.copy(finished = on) } })
}
