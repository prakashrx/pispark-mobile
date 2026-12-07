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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.pispark.app.BuildConfig
import dev.pispark.app.R
import dev.pispark.app.ui.SystemBarIcons
import dev.pispark.app.ui.TopBar
import dev.pispark.app.updates.Update
import dev.pispark.app.updates.Updating
import dev.pispark.app.updates.updateLabel

/** The app's own few settings: the lock, and which version this is (with a newer one when there is). */
@Composable
fun SettingsPage(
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
            Column(Modifier.padding(horizontal = 20.dp)) {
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
