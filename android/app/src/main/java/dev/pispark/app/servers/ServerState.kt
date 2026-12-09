package dev.pispark.app.servers

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.pispark.app.R
import dev.pispark.app.ui.Signal
import dev.pispark.app.ui.serverColor
import dev.pispark.app.web.NowState

/** What the app knows of a server's state: its Now once heard, or that it couldn't be reached. */
sealed interface ServerState {
    data object Asking : ServerState

    data object Unreachable : ServerState

    /** Its Now, and the PiSpark [version] it runs with a newer one ready to install ([update]) when it says so, and its [apps]. */
    data class Known(
        val now: NowState,
        val version: String = "",
        val update: String? = null,
        val apps: List<HostApp> = emptyList(),
    ) : ServerState
}

/** A server's state in words, and the colour they take (none when all is quiet). Colour never says more than the words. */
@Composable
fun describe(state: ServerState?): Pair<String, Color?> =
    when (state) {
        null, ServerState.Asking -> {
            stringResource(R.string.server_asking) to null
        }

        ServerState.Unreachable -> {
            stringResource(R.string.server_unreachable) to null
        }

        is ServerState.Known -> {
            val now = state.now
            when {
                now.waiting > 0 -> pluralStringResource(R.plurals.server_waiting, now.waiting, now.waiting) to Signal.waiting
                now.failed > 0 -> pluralStringResource(R.plurals.server_failed, now.failed, now.failed) to Signal.failed
                now.live -> stringResource(R.string.server_working) to MaterialTheme.colorScheme.primary
                else -> stringResource(R.string.server_quiet) to null
            }
        }
    }

/** A server's calm tile: a server glyph, with a thin line of the server's colour along its foot. */
@Composable
fun ServerGlyph(
    server: Server,
    dim: Boolean = false,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .size(36.dp)
            .alpha(if (dim) 0.55f else 1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_server),
            null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(3.dp)
                .background(serverColor(server.color)),
        )
    }
}
