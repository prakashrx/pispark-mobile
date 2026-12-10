package dev.pispark.app.servers

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.pispark.app.R
import dev.pispark.app.ui.AgentIcon
import dev.pispark.app.ui.LineIcon
import dev.pispark.app.ui.SectionLabel
import dev.pispark.app.ui.Signal
import dev.pispark.app.web.LineKind
import dev.pispark.app.web.NowLine
import dev.pispark.app.web.lineKind
import java.time.Duration
import java.time.Instant

/** A line of Now and the server it is on. */
data class ServerLine(
    val server: Server,
    val line: NowLine,
)

/** Every server's Now as one: what wants the person (what asks, then what didn't work), what is at work, what is new. */
data class CombinedNow(
    val needs: List<ServerLine>,
    val working: List<ServerLine>,
    val away: List<ServerLine>,
)

/** A new line, as the person cleared it: the same line changing again comes back. */
val ServerLine.cleared get() = "${server.id}:${line.key}:${line.at}"

/**
 * The servers' Now, newest first in each group; a server not heard from has nothing in it. What is new
 * leaves out what is at work (it shows there) and what the person has just [cleared].
 */
fun combinedNow(
    servers: List<Server>,
    states: Map<String, ServerState>,
    cleared: Set<String> = emptySet(),
): CombinedNow {
    fun lines(pick: (ServerState.Known) -> List<NowLine>) =
        servers
            .flatMap { server -> (states[server.id] as? ServerState.Known)?.let(pick).orEmpty().map { ServerLine(server, it) } }
            .sortedByDescending { it.line.at.orEmpty() }
    val items = { kind: LineKind -> { known: ServerState.Known -> known.now.items.filter { it.lineKind == kind } } }
    return CombinedNow(
        needs = lines(items(LineKind.Waiting)) + lines(items(LineKind.Failed)),
        working = lines { it.now.working },
        away =
            lines { known ->
                val working =
                    known.now.working
                        .map { it.key }
                        .toSet()
                known.now.items.filter { it.lineKind == LineKind.Away && it.key !in working }
            }.filter { it.cleared !in cleared },
    )
}

/**
 * Now, across every server: each line taps through to where it happened, on its server. What is new can be
 * cleared, a line with a swipe or all at once ([onClear]): it is then seen, there and on every device.
 */
@Composable
fun NowTab(
    now: CombinedNow,
    onOpen: (Server, String?) -> Unit,
    onClear: (List<ServerLine>) -> Unit,
    top: LazyListScope.() -> Unit,
) {
    LazyColumn(Modifier.padding(horizontal = 20.dp)) {
        top()
        group(R.string.needs_you, now.needs, onOpen) { line ->
            if (line.lineKind == LineKind.Failed) Dot(Signal.failed) else Dot(Signal.waiting)
        }
        group(R.string.now_working, now.working, onOpen) {
            CircularProgressIndicator(
                Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.outline,
            )
        }
        if (now.away.isNotEmpty()) {
            item(key = "label:away") {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.now_away),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onClear(now.away) }, contentPadding = PaddingValues(start = 12.dp, top = 8.dp, bottom = 8.dp)) {
                        Text(stringResource(R.string.clear_all), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            items(now.away, key = { "away:${it.server.id}:${it.line.key}" }) { each ->
                Clearable(onClear = { onClear(listOf(each)) }) {
                    NowRow(each.server, each.line, onOpen = { onOpen(each.server, each.line.route) }) { Ago(each.line.at) }
                }
            }
        }
        if (now.needs.isEmpty() && now.working.isEmpty() && now.away.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.now_quiet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
        }
    }
}

private fun LazyListScope.group(
    label: Int,
    lines: List<ServerLine>,
    onOpen: (Server, String?) -> Unit,
    end: @Composable (NowLine) -> Unit,
) {
    if (lines.isEmpty()) return
    item(key = "label:$label") { SectionLabel(stringResource(label)) }
    items(lines, key = { "$label:${it.server.id}:${it.line.key}" }) { (server, line) ->
        NowRow(server, line, onOpen = { onOpen(server, line.route) }) { end(line) }
    }
}

/** One line: whose it is (its icon), what, then the words and which server, and its mark at the end. */
@Composable
private fun NowRow(
    server: Server,
    line: NowLine,
    onOpen: () -> Unit,
    end: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onOpen)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AgentIcon(server.origin, line.icon, line.source, LineIcon)
        Column(Modifier.weight(1f)) {
            Text(line.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(line.detail.takeIf { it.isNotBlank() }, server.name).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.width(28.dp), contentAlignment = Alignment.CenterEnd) { end() }
    }
}

/** A line that a swipe either way clears, over a quiet "Seen" that shows as it moves. */
@Composable
private fun Clearable(
    onClear: () -> Unit,
    content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState()
    LaunchedEffect(state.currentValue) {
        if (state.currentValue != SwipeToDismissBoxValue.Settled) {
            onClear()
            state.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }
    val seen = stringResource(R.string.seen)
    SwipeToDismissBox(
        state = state,
        // A swipe isn't the only way: screen readers offer the same.
        modifier = Modifier.semantics { customActions = listOf(CustomAccessibilityAction(seen) { onClear().let { true } }) },
        backgroundContent = {
            val start = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Row(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (start) Arrangement.Start else Arrangement.End,
            ) {
                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(seen, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp))
            }
        },
    ) {
        Box(Modifier.background(MaterialTheme.colorScheme.background)) { content() }
    }
}

@Composable
private fun Dot(color: androidx.compose.ui.graphics.Color) {
    Box(Modifier.size(8.dp).background(color, CircleShape))
}

@Composable
private fun Ago(at: String?) {
    val words = at?.let { ago(it, Instant.now()) } ?: return
    Text(
        words.ifEmpty {
            stringResource(R.string.ago_now)
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline,
    )
}

/** How long ago, in a few letters: "5m", "3h", "2d", or "" for under a minute. Null for a time that can't be read. */
fun ago(
    at: String,
    now: Instant,
): String? {
    val then = runCatching { Instant.parse(at) }.getOrNull() ?: return null
    val minutes = Duration.between(then, now).toMinutes().coerceAtLeast(0)
    return when {
        minutes < 1 -> ""
        minutes < 60 -> "${minutes}m"
        minutes < 24 * 60 -> "${minutes / 60}h"
        else -> "${minutes / (24 * 60)}d"
    }
}
