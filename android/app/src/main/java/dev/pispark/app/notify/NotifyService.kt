package dev.pispark.app.notify

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.webkit.CookieManager
import androidx.core.app.ServiceCompat
import dev.pispark.app.servers.Server
import dev.pispark.app.servers.fetchNow
import dev.pispark.app.store
import dev.pispark.app.widget.heardForWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/** After a change, how long before Now is read again: a working session changes often. */
private const val SETTLE_MS = 3_000L

/** Waits before reconnecting to a server that can't be reached, growing to a minute. */
private const val RETRY_FIRST_MS = 2_000L
private const val RETRY_MOST_MS = 60_000L

/**
 * Keeps one connection open to each server notifications are on for: PiSpark's own live stream
 * (`GET /api/live`, server-sent events, signed in as the page is). When it says something changed, the
 * server's Now (`GET /api/now`) is read again and the notifications follow it. A dropped connection comes
 * back by itself, at once when the network does; Now is read again on every return, so nothing is missed.
 */
class NotifyService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val network = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val lock = Mutex()
    private lateinit var notifier: Notifier
    private val reached = mutableSetOf<String>()
    private var watched = 0
    private val callback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                this@NotifyService.network.tryEmit(Unit)
            }
        }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        notifier = Notifier(this)
        // Before Android 14 a connection like this needs no type.
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, ONGOING_ID, notifier.ongoing(0, 0), type)
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(callback)
        scope.launch {
            store.saved
                .map { saved -> saved.notify to saved.servers.filter { it.id !in saved.notify.off } }
                .distinctUntilChanged()
                .collectLatest { (notify, servers) ->
                    if (!notify.on) {
                        notifier.clear()
                        stopSelf()
                        return@collectLatest
                    }
                    lock.withLock {
                        notifier.keep(servers)
                        reached.retainAll(servers.map { it.id }.toSet())
                        watched = servers.size
                        showReached()
                    }
                    coroutineScope { servers.forEach { launch { watch(it) } } }
                }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ) = START_STICKY

    override fun onDestroy() {
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(callback)
        scope.cancel()
        super.onDestroy()
    }

    /** One server, for as long as it is watched: read its Now, follow its stream, and again when it drops. */
    private suspend fun watch(server: Server) {
        var wait = RETRY_FIRST_MS
        while (true) {
            val heard = coroutineScope { follow(server) }
            setReached(server, false)
            if (heard) wait = RETRY_FIRST_MS
            withTimeoutOrNull(wait) { network.first() }
            wait = (wait * 2).coerceAtMost(RETRY_MOST_MS)
        }
    }

    /** Follows a server's stream until it ends; whether it was heard at all. */
    private suspend fun CoroutineScope.follow(server: Server): Boolean {
        val changes = Channel<Unit>(Channel.CONFLATED)
        val reader =
            launch {
                for (change in changes) {
                    refresh(server)
                    delay(SETTLE_MS)
                }
            }
        changes.trySend(Unit)
        val heard =
            runCatching {
                val connection = URL("${server.origin}/api/live").openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 10_000
                    // PiSpark pings every 15 seconds while quiet: a longer silence is a dead connection.
                    connection.readTimeout = 40_000
                    connection.instanceFollowRedirects = false
                    connection.setRequestProperty("Accept", "text/event-stream")
                    CookieManager.getInstance().getCookie(server.origin)?.let { connection.setRequestProperty("Cookie", it) }
                    if (connection.responseCode != 200) return@runCatching false
                    setReached(server, true)
                    connection.inputStream.bufferedReader().use { input ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val line = input.readLine() ?: break
                            if (line.startsWith("data:")) changes.trySend(Unit)
                        }
                    }
                    true
                } finally {
                    connection.disconnect()
                }
            }.getOrDefault(false)
        changes.close()
        reader.cancel()
        return heard
    }

    private suspend fun refresh(server: Server) {
        val now = fetchNow(server.origin) ?: return
        lock.withLock { notifier.update(server, now.items, store.saved.value.notify, now.muted) }
        heardForWidget(this, server, now.now)
    }

    private suspend fun setReached(
        server: Server,
        yes: Boolean,
    ) = lock.withLock {
        val changed = if (yes) reached.add(server.id) else reached.remove(server.id)
        if (changed) showReached()
    }

    private fun showReached() = notifier.showOngoing(reached.size, watched)
}
