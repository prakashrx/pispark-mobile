package dev.pispark.app.servers

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import dev.pispark.app.web.NowState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** After a change, how long before Now is read again: a working session changes often. */
private const val SETTLE_MS = 3_000L

/** Waits before reconnecting to a server that can't be reached, growing to a minute. */
const val RETRY_FIRST_MS = 2_000L
const val RETRY_MOST_MS = 60_000L

/** PiSpark pings its live stream every 15 seconds while quiet: a longer silence is a dead connection. */
private const val SILENCE_MS = 40_000
private const val CONNECT_MS = 10_000

/** How a server's live stream went. */
enum class Followed {
    /** It ended as streams do (PiSpark ends each after a while): connect again at once. */
    Ended,

    /** It couldn't be opened, or went silent: the server is out of reach. */
    Failed,

    /** The server refused this phone's sign-in. */
    SignedOut,
}

/** What the app knows of a server once its stream [followed] as it did; null keeps what it knew (a stream ending). */
fun stateAfter(followed: Followed): ServerState? =
    when (followed) {
        Followed.Ended -> null
        Followed.Failed -> ServerState.Unreachable
        Followed.SignedOut -> ServerState.SignedOut
    }

/** How long to wait before connecting again: a moment after a stream that ended, else twice the last wait, to a minute. */
fun retryAfter(
    followed: Followed,
    last: Long,
): Long = if (followed == Followed.Ended) RETRY_FIRST_MS else (last * 2).coerceIn(RETRY_FIRST_MS, RETRY_MOST_MS)

/** A server's Now as its page told it: what it runs and its apps stay as last heard. */
fun ServerState?.withNow(now: NowState): ServerState.Known = (this as? ServerState.Known)?.copy(now = now) ?: ServerState.Known(now)

/**
 * How each of the person's servers stands, live: one connection to each server's own stream (`GET /api/live`),
 * kept while anyone needs it ([hold]: the app on screen, the notifications), and nothing while no one does.
 * When a server says something changed, its Now (`GET /api/now`) is read again. A dropped connection comes back
 * by itself, at once when the network does. [onState] is told each server's new state (the widget follows it).
 */
class ServerWatch(
    private val context: Context,
    private val store: Store,
    private val onState: suspend (Server, ServerState) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state = MutableStateFlow(mapOf<String, ServerState>())
    private val network = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val holders = mutableSetOf<String>()
    private var running: Job? = null
    private val callback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                this@ServerWatch.network.tryEmit(Unit)
            }
        }

    /** Each server's state, by its id; a server not heard from yet has none. */
    val states: StateFlow<Map<String, ServerState>> = state.asStateFlow()

    /** Someone ([who]) needs the servers watched: it starts with the first. */
    fun hold(who: String) =
        synchronized(holders) {
            if (holders.add(who) && holders.size == 1) start()
        }

    /** [who] no longer needs it: it stops with the last. What was known stays, until watched again. */
    fun release(who: String) =
        synchronized(holders) {
            if (holders.remove(who) && holders.isEmpty()) stop()
        }

    /** A server's page said how it stands: the same as hearing it here. */
    fun heard(
        id: String,
        now: NowState,
    ) {
        scope.launch { set(id, state.value[id].withNow(now)) }
    }

    private fun start() {
        context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(callback)
        running =
            scope.launch {
                // Renaming a server doesn't reconnect it: only which servers there are, and where.
                store.saved
                    .map { saved -> saved.servers.map { it.id to it.origin } }
                    .distinctUntilChanged()
                    .collectLatest { servers ->
                        val ids = servers.map { it.first }.toSet()
                        state.update { known -> known.filterKeys { it in ids } }
                        coroutineScope { servers.forEach { (id, origin) -> launch { watch(id, origin) } } }
                    }
            }
    }

    private fun stop() {
        context.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(callback)
        running?.cancel()
        running = null
    }

    /** One server, for as long as it is watched: follow its stream, and again when it drops. */
    private suspend fun watch(
        id: String,
        origin: String,
    ) {
        var wait = 0L
        while (true) {
            val followed = coroutineScope { follow(id, origin) }
            // Stopped watching (the app left the screen): the connection was closed here, not lost.
            currentCoroutineContext().ensureActive()
            stateAfter(followed)?.let { set(id, it) }
            wait = retryAfter(followed, wait)
            withTimeoutOrNull(wait) { network.first() }
        }
    }

    /** Follows a server's stream until it ends, reading its Now when it opens and after each change. */
    private suspend fun CoroutineScope.follow(
        id: String,
        origin: String,
    ): Followed {
        val changes = Channel<Unit>(Channel.CONFLATED)
        val reader =
            launch {
                for (change in changes) {
                    when (val now = fetchNow(origin)) {
                        is Reply.Ok -> {
                            set(id, now.value.known())
                        }

                        Reply.SignedOut -> {
                            set(id, ServerState.SignedOut)
                        }

                        Reply.Unreachable -> {}
                    }
                    delay(SETTLE_MS)
                }
            }
        val followed =
            runCatching {
                request(origin, "/api/live", SILENCE_MS) { connection ->
                    // A read blocks without seeing cancellation: closing the connection ends it at once.
                    val closer = launch { runCatching { awaitCancellation() }.also { connection.disconnect() } }
                    try {
                        connection.connectTimeout = CONNECT_MS
                        connection.setRequestProperty("Accept", "text/event-stream")
                        val status = connection.responseCode
                        when {
                            signedOut(status) -> {
                                Followed.SignedOut
                            }

                            status != 200 -> {
                                Followed.Failed
                            }

                            else -> {
                                changes.trySend(Unit)
                                connection.inputStream.bufferedReader().use { input ->
                                    while (true) {
                                        val line = input.readLine() ?: break
                                        if (line.startsWith("data:")) changes.trySend(Unit)
                                    }
                                }
                                Followed.Ended
                            }
                        }
                    } finally {
                        closer.cancel()
                    }
                }
            }.getOrDefault(Followed.Failed)
        changes.close()
        reader.cancel()
        return followed
    }

    private suspend fun set(
        id: String,
        to: ServerState,
    ) {
        val before = state.value[id]
        state.update { it + (id to to) }
        if (before == to) return
        store.saved.value.servers
            .find { it.id == id }
            ?.let { onState(it, to) }
    }
}
