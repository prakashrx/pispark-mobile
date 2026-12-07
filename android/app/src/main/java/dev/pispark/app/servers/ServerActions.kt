package dev.pispark.app.servers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.pispark.app.R

/** PiSpark's own pages the app can open straight away: they belong to the server, so the app only goes there. */
object ServerPage {
    const val SETTINGS = "#/settings"
    const val REMOTE = "#/settings/remote"
    const val BACKGROUND = "#/settings/background"
    const val ABOUT = "#/settings/about"
}

/**
 * A long press on a server: Android's own sheet from the bottom, with the server, what it runs and how it
 * stands, then what can be done with it, as plain rows. [muted] is null while notifications are off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerActions(
    server: Server,
    state: ServerState?,
    muted: Boolean?,
    onPage: (route: String) -> Unit,
    onMute: (Boolean) -> Unit,
    onRename: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val known = state as? ServerState.Known
    val (words, _) = describe(state)

    fun act(then: () -> Unit) {
        onDismiss()
        then()
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ServerGlyph(server, dim = state == ServerState.Unreachable)
                Column(Modifier.weight(1f)) {
                    Text(server.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(known?.version?.takeIf { it.isNotEmpty() }?.let { "PiSpark $it" }, words).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            known?.update?.let { version ->
                Action(
                    stringResource(R.string.server_update, version),
                    MaterialTheme.colorScheme.primary,
                ) { act { onPage(ServerPage.ABOUT) } }
            }
            muted?.let { on ->
                Action(stringResource(if (on) R.string.server_unmute else R.string.server_mute)) { act { onMute(!on) } }
            }
            Action(stringResource(R.string.server_settings)) { act { onPage(ServerPage.SETTINGS) } }
            Action(stringResource(R.string.server_remote)) { act { onPage(ServerPage.REMOTE) } }
            Action(stringResource(R.string.server_background)) { act { onPage(ServerPage.BACKGROUND) } }
            Action(stringResource(R.string.server_rename)) { act(onRename) }
            Action(stringResource(R.string.server_remove), MaterialTheme.colorScheme.error) { act(onRemove) }
        }
    }
}

@Composable
private fun Action(
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = color,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 24.dp, vertical = 15.dp),
    )
}
