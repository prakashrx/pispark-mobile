package dev.pispark.app.pairing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.pispark.app.R
import dev.pispark.app.servers.suggestedName
import dev.pispark.app.ui.Mark
import dev.pispark.app.ui.Signal
import kotlinx.coroutines.launch
import java.net.URI

/**
 * A scanned code names its server: ask "this one?" before pairing, and say what pairing allows. Pairing
 * happens here; when it worked, [onPaired] opens the server. A refused code says why and where a new one is.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmPairing(
    link: PairingLink,
    onPaired: (name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val name = link.name ?: suggestedName(link.origin)
    var pairing by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Paired?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Mark(44.dp)
                Column {
                    Text(name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        URI(link.origin).authority,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            val words =
                when (problem) {
                    Paired.CodeRefused -> stringResource(R.string.pair_refused)
                    Paired.Full -> stringResource(R.string.pair_full, name)
                    Paired.Unreachable -> stringResource(R.string.pair_unreachable, name)
                    else -> stringResource(R.string.pair_note, name)
                }
            Text(
                words,
                style = MaterialTheme.typography.bodyMedium,
                color = if (problem == null) MaterialTheme.colorScheme.onSurfaceVariant else Signal.failed,
            )
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.pair_not_this), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (problem != Paired.CodeRefused) {
                    TextButton(enabled = !pairing, onClick = {
                        pairing = true
                        problem = null
                        scope.launch {
                            val result = pair(link, deviceName(context))
                            pairing = false
                            if (result == Paired.Yes) onPaired(name) else problem = result
                        }
                    }) { Text(stringResource(if (pairing) R.string.pairing else R.string.pair_with, name)) }
                }
            }
        }
    }
}
