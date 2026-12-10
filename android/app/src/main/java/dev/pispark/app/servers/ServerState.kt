package dev.pispark.app.servers

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.pispark.app.R
import dev.pispark.app.ui.Signal
import dev.pispark.app.ui.serverColor
import dev.pispark.app.web.LineKind
import dev.pispark.app.web.NowState
import dev.pispark.app.web.lineKind

/** What the app knows of a server's state, once heard: its Now, that it couldn't be reached, or that it needs pairing again. */
sealed interface ServerState {
    data object Unreachable : ServerState

    /** It answers, but no longer to this phone's sign-in: it needs pairing again. */
    data object SignedOut : ServerState

    /** Its Now, and the PiSpark [version] it runs with a newer one ready to install ([update]) when it says so, and its [apps]. */
    data class Known(
        val now: NowState,
        val version: String = "",
        val update: String? = null,
        val apps: List<HostApp> = emptyList(),
        /** Apps whose news never notifies. */
        val muted: List<String> = emptyList(),
    ) : ServerState
}

/**
 * A server's state in words, and the colour they take (none when all is quiet): what wants the person first,
 * else what works and what is new there ("1 working · 2 new"). Colour never says more than the words.
 */
@Composable
fun describe(state: ServerState?): Pair<String, Color?> =
    when (state) {
        null -> {
            stringResource(R.string.server_asking) to null
        }

        ServerState.Unreachable -> {
            stringResource(R.string.server_unreachable) to null
        }

        ServerState.SignedOut -> {
            stringResource(R.string.server_signed_out) to null
        }

        is ServerState.Known -> {
            val now = state.now
            val working = now.working.size
            val new = now.items.count { it.lineKind == LineKind.Away }
            val busy =
                listOfNotNull(
                    pluralStringResource(R.plurals.server_working_count, working, working).takeIf { working > 0 },
                    pluralStringResource(R.plurals.server_new_count, new, new).takeIf { new > 0 },
                ).joinToString(" · ")
            when {
                now.waiting > 0 -> pluralStringResource(R.plurals.server_waiting, now.waiting, now.waiting) to Signal.waiting

                now.failed > 0 -> pluralStringResource(R.plurals.server_failed, now.failed, now.failed) to Signal.failed

                busy.isNotEmpty() -> busy to null

                // A PiSpark from before says only that something works, not what.
                now.live -> stringResource(R.string.server_working) to null

                else -> stringResource(R.string.server_quiet) to null
            }
        }
    }

/** The dot on a server's tile: how it stands at a glance, with [describe]'s words beside it. */
@Composable
private fun dotOf(state: ServerState): Color =
    when {
        state !is ServerState.Known -> MaterialTheme.colorScheme.outline
        state.now.waiting > 0 -> Signal.waiting
        state.now.failed > 0 -> Signal.failed
        else -> Signal.reached
    }

/**
 * A server's tile: its initial in the server's own colour, and when [state] is given, a dot at its corner for
 * how it stands. [dim] for a server that can't be reached.
 */
@Composable
fun ServerGlyph(
    server: Server,
    state: ServerState? = null,
    dim: Boolean = false,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.size(40.dp).alpha(if (dim) 0.55f else 1f)) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                server.name
                    .trim()
                    .take(1)
                    .uppercase()
                    .ifEmpty { "·" },
                style = MaterialTheme.typography.titleMedium,
                color = serverColor(server.color),
            )
        }
        state?.let {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 3.dp, y = 3.dp)
                    .size(13.dp)
                    .background(MaterialTheme.colorScheme.background, CircleShape)
                    .padding(2.5.dp)
                    .background(dotOf(it), CircleShape),
            )
        }
    }
}
