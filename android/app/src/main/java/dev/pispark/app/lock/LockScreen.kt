package dev.pispark.app.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.pispark.app.R
import dev.pispark.app.ui.Mark
import dev.pispark.app.ui.SystemBarIcons

/** Covers everything while locked, with PiSpark's mark and a quiet way to ask again; touches don't reach what's underneath. */
@Composable
fun LockScreen(onUnlock: () -> Unit) {
    SystemBarIcons(MaterialTheme.colorScheme.background)
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Mark(56.dp)
            TextButton(onClick = onUnlock) { Text(stringResource(R.string.unlock)) }
        }
    }
}
