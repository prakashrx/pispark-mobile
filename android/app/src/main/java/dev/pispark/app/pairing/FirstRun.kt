package dev.pispark.app.pairing

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.pispark.app.R
import dev.pispark.app.ui.ActionRow
import dev.pispark.app.ui.Mark
import dev.pispark.app.ui.SystemBarIcons

/** No servers yet: what the app is, and the way in. Scanning first; typing an address as the fallback. */
@Composable
fun FirstRun(
    onScan: () -> Unit,
    onType: () -> Unit,
) {
    SystemBarIcons(MaterialTheme.colorScheme.background)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 28.dp)) {
            Spacer(Modifier.weight(1f))
            Mark(56.dp)
            Spacer(Modifier.height(22.dp))
            Text(stringResource(R.string.first_title), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.first_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1.4f))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ActionRow(R.drawable.ic_scan, stringResource(R.string.scan_code), onScan)
            ActionRow(R.drawable.ic_keyboard, stringResource(R.string.type_address), onType, muted = true)
            Spacer(Modifier.height(36.dp))
        }
    }
}
