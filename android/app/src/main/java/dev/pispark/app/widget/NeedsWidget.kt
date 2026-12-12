package dev.pispark.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import dev.pispark.app.R
import dev.pispark.app.servers.Server
import dev.pispark.app.servers.ServerState
import dev.pispark.app.ui.Shortcut
import dev.pispark.app.ui.openIntent
import dev.pispark.app.web.LineKind
import dev.pispark.app.web.lineKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** One thing that needs the person, as the widget shows it: what, which server, and where a tap goes. */
@Serializable
data class WidgetLine(
    val server: String,
    val serverName: String,
    val title: String,
    val detail: String,
    val route: String? = null,
)

/** What the widget shows: each server's lines, and the servers that can't be reached just now ([away]), whose lines may be stale. */
@Serializable
data class WidgetData(
    val lines: Map<String, List<WidgetLine>> = emptyMap(),
    val away: Set<String> = emptySet(),
) {
    val all get() = lines.values.flatten()
}

/** The widget once [server] is heard as [state]: its lines when known, marked away when it can't be reached. */
fun widgetAfter(
    before: WidgetData,
    server: Server,
    state: ServerState,
): WidgetData =
    when (state) {
        is ServerState.Known -> {
            val lines =
                state.now.items
                    .filter { it.lineKind == LineKind.Waiting || it.lineKind == LineKind.Failed }
                    .map { WidgetLine(server.id, server.name, it.title, it.detail, it.route) }
            WidgetData((before.lines + (server.id to lines)).filterValues { it.isNotEmpty() }, before.away - server.id)
        }

        ServerState.Unreachable, ServerState.SignedOut -> {
            before.copy(away = before.away + server.id)
        }
    }

/** Only [servers]: the ones removed from the app leave the widget. */
fun widgetKeeping(
    before: WidgetData,
    servers: List<Server>,
): WidgetData {
    val ids = servers.map { it.id }.toSet()
    return WidgetData(before.lines.filterKeys { it in ids }, before.away.intersect(ids))
}

private val json = Json { ignoreUnknownKeys = true }

private fun file(context: Context) = File(context.filesDir, "widget.json")

/** One change at a time: each starts from what the last one left. */
private val writing = Mutex()

/** What the widget last knew, as written. */
private fun readWidget(context: Context): WidgetData =
    runCatching { json.decodeFromString<WidgetData>(file(context).readText()) }.getOrDefault(WidgetData())

private val opening = Any()
private var shown: MutableStateFlow<WidgetData>? = null

/**
 * What the widget shows, as it changes: read from the file once per process, then set by each
 * change. A widget being drawn follows it: Glance calls [NeedsWidget.provideGlance] only when a
 * session starts, and the session lives on across updates.
 */
private fun shownIn(context: Context): MutableStateFlow<WidgetData> =
    synchronized(opening) { shown ?: MutableStateFlow(readWidget(context)).also { shown = it } }

/** Changes what the widget shows, and redraws it when that changed. Written whole, so it is never half written. */
private suspend fun changeWidget(
    context: Context,
    edit: (WidgetData) -> WidgetData,
) {
    val changed =
        writing.withLock {
            val before = shownIn(context).value
            val after = edit(before)
            if (after == before) return@withLock false
            try {
                val next = File(context.filesDir, "widget.json.next")
                next.writeText(json.encodeToString(after))
                Files.move(next.toPath(), file(context).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                shownIn(context).value = after
                true
            } catch (_: java.io.IOException) {
                // Shown again from the next change.
                false
            }
        }
    // A widget being drawn follows `shown`; one that isn't is drawn afresh.
    if (changed) NeedsWidget().updateAll(context)
}

/** A server heard as [state]: what needs the person there goes to the widget, or that it can't be reached. */
suspend fun heardForWidget(
    context: Context,
    server: Server,
    state: ServerState,
) = changeWidget(context) { widgetAfter(it, server, state) }

/** Servers removed from the app leave the widget too. */
suspend fun keepForWidget(
    context: Context,
    servers: List<Server>,
) = changeWidget(context) { widgetKeeping(it, servers) }

private const val SHOWN = 3

/** The count takes the app's own "waiting" colour (Signal.waiting), as Now's does. */
private val WAITING = ColorProvider(day = Color(0xFFB26A00), night = Color(0xFFE8A23C))

/** The home-screen widget: what needs you on every server, a tap away. Quiet when nothing does. */
class NeedsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val data: StateFlow<WidgetData> = shownIn(context)
        provideContent {
            val widget by data.collectAsState()
            GlanceTheme { Content(context, widget.all, widget.away) }
        }
    }
}

@Composable
private fun Content(
    context: Context,
    lines: List<WidgetLine>,
    away: Set<String>,
) {
    val muted = GlanceTheme.colors.onSurfaceVariant
    Column(
        GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp)
            .padding(16.dp)
            .clickable(actionStartActivity(openIntent(context, Shortcut("", null)))),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                context.getString(R.string.needs_you),
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                modifier = GlanceModifier.defaultWeight(),
            )
            if (lines.isNotEmpty()) {
                Box(
                    GlanceModifier.background(WAITING).cornerRadius(10.dp).padding(horizontal = 7.dp, vertical = 1.dp),
                ) {
                    Text(lines.size.toString(), style = TextStyle(color = GlanceTheme.colors.surface, fontSize = 12.sp))
                }
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        if (lines.isEmpty()) {
            Text(context.getString(R.string.widget_quiet), style = TextStyle(color = muted, fontSize = 13.sp))
        }
        lines.take(SHOWN).forEach { line ->
            Column(
                GlanceModifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .clickable(actionStartActivity(openIntent(context, Shortcut(line.server, line.route)))),
            ) {
                Text(line.title, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp))
                Text(
                    // A server that can't be reached says so: its line may already be answered.
                    listOf(line.detail, line.serverName, context.getString(R.string.server_unreachable).takeIf { line.server in away })
                        .filter { !it.isNullOrBlank() }
                        .joinToString(" · "),
                    maxLines = 1,
                    style = TextStyle(color = muted, fontSize = 12.sp),
                )
            }
        }
        if (lines.size > SHOWN) {
            Text(context.getString(R.string.widget_more, lines.size - SHOWN), style = TextStyle(color = muted, fontSize = 12.sp))
        }
        Spacer(GlanceModifier.size(0.dp))
    }
}

/** Android's side of the widget. */
class NeedsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NeedsWidget()
}
