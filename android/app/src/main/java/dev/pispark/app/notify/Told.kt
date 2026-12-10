package dev.pispark.app.notify

import dev.pispark.app.servers.Notify
import dev.pispark.app.web.LineKind
import dev.pispark.app.web.NowLine
import dev.pispark.app.web.busy
import dev.pispark.app.web.lineKind

/**
 * Which lines of a server's Now are told, given the person's [notify] settings and the apps they [muted]:
 * what asks them and what didn't work, as the settings say; and a finished session only once it has stopped,
 * and only when it is news: shown already ([before]), or not among what was [earlier] heard. Before anything
 * was heard ([earlier] null), finished sessions stay quiet: they finished before the app was listening.
 */
fun toldLines(
    now: List<NowLine>,
    notify: Notify,
    muted: List<String>,
    before: Set<String>,
    earlier: Set<String>?,
): List<NowLine> =
    now.filter { line ->
        notify.tells(line.lineKind) && (line.lineKind != LineKind.Away || toldFinished(line, muted, before, earlier))
    }

private fun toldFinished(
    line: NowLine,
    muted: List<String>,
    before: Set<String>,
    earlier: Set<String>?,
): Boolean {
    val mutedApp = line.route?.removePrefix("#/app/") in muted
    val news = line.key in before || (earlier != null && line.key !in earlier)
    return !mutedApp && !line.busy && news
}

/** What counts as heard for next time: every line but a session still at work, which is news once it finishes. */
fun heardKeys(now: List<NowLine>): Set<String> = now.filterNot { it.lineKind == LineKind.Away && it.busy }.map { it.key }.toSet()
