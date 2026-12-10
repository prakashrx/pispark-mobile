package dev.pispark.app.notify

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.ServiceCompat
import dev.pispark.app.servers.ServerState
import dev.pispark.app.store
import dev.pispark.app.watch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private const val HOLDER = "notifications"

/**
 * Keeps the app's [dev.pispark.app.servers.ServerWatch] going while the app is away, so each server's Now
 * is heard at once, and the notifications follow it: new lines are told, lines gone are taken away. The
 * quiet "connected" notification says how many servers are reached.
 */
class NotifyService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var notifier: Notifier

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        notifier = Notifier(this)
        // Before Android 14 a connection like this needs no type.
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, ONGOING_ID, notifier.ongoing(0, 0), type)
        watch.hold(HOLDER)
        // What was last told for each server, so a server is told again only when its Now or the settings change.
        var told = mapOf<String, Any>()
        scope.launch {
            store.saved.combine(watch.states) { saved, states -> saved to states }.collect { (saved, states) ->
                val notify = saved.notify
                if (!notify.on) {
                    notifier.clear()
                    stopSelf()
                    return@collect
                }
                val servers = saved.servers.filter { it.id !in notify.off }
                notifier.keep(servers)
                val known = servers.mapNotNull { server -> (states[server.id] as? ServerState.Known)?.let { server to it } }
                known.forEach { (server, state) ->
                    val now = state to notify
                    if (told[server.id] != now) notifier.update(server, state.now.items, notify, state.muted)
                }
                told = known.associate { (server, state) -> server.id to (state to notify) }
                notifier.showOngoing(known.size, servers.size)
            }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ) = START_STICKY

    override fun onDestroy() {
        watch.release(HOLDER)
        scope.cancel()
        super.onDestroy()
    }
}
