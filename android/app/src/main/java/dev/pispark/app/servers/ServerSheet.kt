package dev.pispark.app.servers

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.pispark.app.R
import dev.pispark.app.updates.Update

/**
 * The person pressed the server's name in PiSpark: every server, each with its colour, its name and how it
 * stands in words (what waits, what didn't work, at work), the one on screen marked. Tap one to go there.
 * Quiet text actions at the foot: the full list (to add, rename or remove), and an update of the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerSheet(
    servers: List<Server>,
    current: String,
    states: Map<String, ServerState>,
    update: Update?,
    onPick: (Server) -> Unit,
    onAll: () -> Unit,
    onUpdate: (Update) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
            Text(
                stringResource(R.string.servers_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            servers.forEach { server ->
                ServerLine(server, here = server.id == current, state = states[server.id], onClick = { onPick(server) })
            }
            Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onAll) { Text(stringResource(R.string.servers_all)) }
                update?.let { TextButton(onClick = { onUpdate(it) }) { Text(stringResource(R.string.update_available, it.version)) } }
            }
        }
    }
}

@Composable
private fun ServerLine(
    server: Server,
    here: Boolean,
    state: ServerState?,
    onClick: () -> Unit,
) {
    val (words, mark) = describe(state)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ServerGlyph(server, dim = state == ServerState.Unreachable)
        Column(Modifier.weight(1f)) {
            Text(
                server.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (here) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (here) stringResource(R.string.server_here, words) else words,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Colour is never the only sign: the words above say the same.
        mark?.let { Box(Modifier.size(8.dp).background(it, CircleShape)) }
    }
}
