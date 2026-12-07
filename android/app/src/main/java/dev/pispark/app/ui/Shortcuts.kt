package dev.pispark.app.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import dev.pispark.app.MainActivity
import dev.pispark.app.R
import dev.pispark.app.servers.Server

/** Where a home-screen shortcut leads: a server, and one of its screens when it is the last one on view. */
data class Shortcut(
    val server: String,
    val route: String?,
)

private const val SERVER = "dev.pispark.app.SERVER"
private const val ROUTE = "dev.pispark.app.ROUTE"
private const val LAST = "last"

/** The shortcut an intent carries, or null for an ordinary start. The route must be one of the page's own (`#/…`). */
fun shortcutOf(intent: Intent?): Shortcut? {
    val server = intent?.getStringExtra(SERVER) ?: return null
    return Shortcut(server, intent.getStringExtra(ROUTE)?.takeIf { it.startsWith("#/") && it.length <= 512 })
}

/** Opens the app on a server, and on one of its screens (a shortcut, a notification). */
fun openIntent(
    context: Context,
    shortcut: Shortcut,
) = Intent(context, MainActivity::class.java)
    .setAction(Intent.ACTION_VIEW)
    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
    .putExtra(SERVER, shortcut.server)
    .apply { shortcut.route?.let { putExtra(ROUTE, it) } }

/**
 * The long-press shortcuts on the app's icon: the last screen on view first, then each server. Android shows
 * about four; the servers come in the person's order.
 */
fun publishShortcuts(
    context: Context,
    servers: List<Server>,
    last: Pair<Server, Pair<String, String>>?,
) {
    val icon = IconCompat.createWithResource(context, R.drawable.shortcut_server)
    val limit = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context).coerceAtMost(4)
    val lastShortcut =
        last?.let { (server, screen) ->
            val (route, title) = screen
            ShortcutInfoCompat
                .Builder(context, LAST)
                .setShortLabel(title.take(24))
                .setLongLabel(context.getString(R.string.shortcut_last, title, server.name).take(48))
                .setIcon(IconCompat.createWithResource(context, R.drawable.shortcut_last))
                .setIntent(openIntent(context, Shortcut(server.id, route)))
                .setRank(0)
                .build()
        }
    val serverShortcuts =
        servers.mapIndexed { index, server ->
            ShortcutInfoCompat
                .Builder(context, "server:${server.id}")
                .setShortLabel(server.name.take(24))
                .setIcon(icon)
                .setIntent(openIntent(context, Shortcut(server.id, null)))
                .setRank(index + 1)
                .build()
        }
    ShortcutManagerCompat.setDynamicShortcuts(context, (listOfNotNull(lastShortcut) + serverShortcuts).take(limit))
}
