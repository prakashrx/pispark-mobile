package dev.pispark.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import dev.pispark.app.R
import dev.pispark.app.onScreen
import dev.pispark.app.servers.Notify
import dev.pispark.app.servers.Server
import dev.pispark.app.ui.Shortcut
import dev.pispark.app.ui.openIntent
import dev.pispark.app.web.AnswerKind
import dev.pispark.app.web.LineAnswer
import dev.pispark.app.web.LineKind
import dev.pispark.app.web.NowLine
import dev.pispark.app.web.answerKind
import dev.pispark.app.web.lineKind

private const val FOR_YOU = "for-you"
private const val CONNECTION = "connection"
private const val GROUP = "dev.pispark.app.NOW"
const val ONGOING_ID = 1

private const val SUMMARY_ID = 2

/**
 * The notifications: one for each line of Now that is told, grouped into one entry in the tray, and the quiet
 * "connected" one Android asks of an app that stays connected. A line makes a sound once, when it is new; it
 * goes when it leaves the server's Now (answered or seen anywhere), and stays gone when swiped away.
 */
class Notifier(
    private val context: Context,
) {
    private val manager = NotificationManagerCompat.from(context)

    /** What each server's told lines are now, and the ones shown (or swiped away) so far. */
    private val lines = mutableMapOf<String, Pair<Server, List<NowLine>>>()
    private val shown = mutableMapOf<String, Map<String, String>>()

    /** Every line of each server's Now last heard, told or not: a finished session is told only when it is new. */
    private val heard = mutableMapOf<String, Set<String>>()

    init {
        val system = context.getSystemService(NotificationManager::class.java)
        system.createNotificationChannel(
            NotificationChannel(FOR_YOU, context.getString(R.string.channel_for_you), NotificationManager.IMPORTANCE_HIGH),
        )
        system.createNotificationChannel(
            NotificationChannel(CONNECTION, context.getString(R.string.channel_connection), NotificationManager.IMPORTANCE_MIN),
        )
    }

    /** The quiet notification of the connection: how many servers are reached. */
    fun ongoing(
        reached: Int,
        of: Int,
    ) = NotificationCompat
        .Builder(context, CONNECTION)
        .setSmallIcon(R.drawable.ic_notify)
        .setContentTitle(
            if (reached == of) {
                context.resources.getQuantityString(R.plurals.connected, of, of)
            } else {
                context.resources.getQuantityString(R.plurals.connected_some, of, reached, of)
            },
        ).setOngoing(true)
        .setSilent(true)
        .setContentIntent(open(Shortcut("", null), ONGOING_ID))
        .build()

    /** A server's Now, heard again: new lines are told, lines gone are taken away. An app the person [muted] tells no news. */
    fun update(
        server: Server,
        now: List<NowLine>,
        notify: Notify,
        muted: List<String> = emptyList(),
    ) {
        val before = shown[server.id].orEmpty()
        val told = toldLines(now, notify, muted, before.keys, heard[server.id])
        heard[server.id] = heardKeys(now)
        val keys = told.map { it.key }.toSet()
        (before.keys - keys).forEach { manager.cancel(idOf(server, it)) }
        // New lines are told with a sound; a line whose words changed is shown again quietly.
        told.forEach { line ->
            when (before[line.key]) {
                null -> {
                    post(server, line, quiet = onScreen)
                }

                line.detail -> {}

                else -> {
                    post(server, line, quiet = true)
                }
            }
        }
        shown[server.id] = told.associate { it.key to it.detail }
        lines[server.id] = server to told
        summary()
    }

    /** Only these servers are told about now: the others' lines go. */
    fun keep(servers: List<Server>) {
        val ids = servers.map { it.id }.toSet()
        (lines.keys - ids).forEach { id ->
            shown[id].orEmpty().keys.forEach { manager.cancel(idOf(lines.getValue(id).first, it)) }
            lines.remove(id)
            shown.remove(id)
            heard.remove(id)
        }
        summary()
    }

    /** Notifications are off: everything goes. */
    fun clear() {
        manager.cancelAll()
        lines.clear()
        shown.clear()
        heard.clear()
    }

    private fun post(
        server: Server,
        line: NowLine,
        quiet: Boolean,
    ) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val id = idOf(server, line.key)
        val notification =
            NotificationCompat
                .Builder(context, FOR_YOU)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(line.title)
                .setContentText(line.detail)
                .setSubText(server.name)
                .setStyle(NotificationCompat.BigTextStyle().bigText(line.detail))
                .setGroup(GROUP)
                .setAutoCancel(true)
                .setSilent(quiet)
                .setCategory(
                    if (line.lineKind ==
                        LineKind.Waiting
                    ) {
                        NotificationCompat.CATEGORY_MESSAGE
                    } else {
                        NotificationCompat.CATEGORY_STATUS
                    },
                ).setContentIntent(open(Shortcut(server.id, line.route), id))
                .apply { line.answer?.let { answer -> actions(server, answer, id).forEach(::addAction) } }
                .build()
        manager.notify(id, notification)
    }

    /** Answering in the notification itself: yes or no, one of the options, or a reply typed in it. */
    private fun actions(
        server: Server,
        answer: LineAnswer,
        id: Int,
    ): List<NotificationCompat.Action> {
        // Each action has its own request code, or Android would hand the same intent to all of them.
        fun fixed(
            label: String,
            value: Answer,
            at: Int,
        ) = NotificationCompat.Action
            .Builder(0, label, answerIntent(context, server.origin, answer, value, id, id * 8 + at))
            .build()
        return when (answer.answerKind) {
            AnswerKind.Confirm -> {
                listOf(
                    fixed(context.getString(R.string.answer_yes), Answer.Choice(true), 1),
                    fixed(context.getString(R.string.answer_no), Answer.Choice(false), 2),
                )
            }

            AnswerKind.Select -> {
                answer.options.take(3).mapIndexed { at, option -> fixed(option.take(24), Answer.Text(option), at + 1) }
            }

            AnswerKind.Typed -> {
                val typed = RemoteInput.Builder(TYPED).setLabel(context.getString(R.string.answer_reply)).build()
                listOf(
                    NotificationCompat.Action
                        .Builder(
                            0,
                            context.getString(R.string.answer_reply),
                            answerIntent(context, server.origin, answer, null, id, id * 8),
                        ).addRemoteInput(typed)
                        .setAllowGeneratedReplies(false)
                        .build(),
                )
            }

            AnswerKind.Other -> {
                emptyList()
            }
        }
    }

    /** The group's one entry: how many things are for the person, and the first lines. */
    private fun summary() {
        val all = lines.values.flatMap { (server, told) -> told.map { server to it } }
        if (all.isEmpty()) return manager.cancel(SUMMARY_ID)
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val count = context.resources.getQuantityString(R.plurals.for_you, all.size, all.size)
        val style = NotificationCompat.InboxStyle().setSummaryText(count)
        all.take(5).forEach { (server, line) -> style.addLine("${line.title} · ${line.detail} · ${server.name}") }
        val notification =
            NotificationCompat
                .Builder(context, FOR_YOU)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(count)
                .setStyle(style)
                .setGroup(GROUP)
                .setGroupSummary(true)
                .setSilent(true)
                .setAutoCancel(true)
                .setContentIntent(open(Shortcut("", null), SUMMARY_ID))
                .build()
        manager.notify(SUMMARY_ID, notification)
    }

    private fun open(
        shortcut: Shortcut,
        id: Int,
    ): PendingIntent =
        PendingIntent.getActivity(
            context,
            id,
            openIntent(context, shortcut),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** Shows the connection's notification again, with how many servers are reached. */
    fun showOngoing(
        reached: Int,
        of: Int,
    ) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        manager.notify(ONGOING_ID, ongoing(reached, of))
    }
}

/** A line's notification id: the same line always has the same one, apart from the ongoing and summary ids. */
private fun idOf(
    server: Server,
    key: String,
) = ("${server.id}\n$key".hashCode() and 0x7fffffff).coerceAtLeast(SUMMARY_ID + 1)
