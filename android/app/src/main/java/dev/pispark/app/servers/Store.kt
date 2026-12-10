package dev.pispark.app.servers

import dev.pispark.app.web.LineKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A PiSpark server on the list. [color] picks its colour from [SERVER_COLORS]: the app's own, never the
 * server's. [custom]: the person named it on this phone, so the server's own name doesn't replace it.
 */
@Serializable
data class Server(
    val id: String,
    val name: String,
    val origin: String,
    val color: Int,
    val custom: Boolean = false,
)

/**
 * Notifications: [on] (they come at once, over a connection to each server), which kinds, and the servers
 * left out. [offered]: Home has asked once, so it doesn't ask again.
 */
@Serializable
data class Notify(
    val on: Boolean = false,
    val offered: Boolean = false,
    val waiting: Boolean = true,
    val failed: Boolean = true,
    val finished: Boolean = false,
    val off: Set<String> = emptySet(),
) {
    /** Whether a line of Now of this kind is told. */
    fun tells(kind: LineKind) =
        when (kind) {
            LineKind.Waiting -> waiting
            LineKind.Failed -> failed
            LineKind.Away -> finished
            LineKind.Other -> false
        }
}

/**
 * Everything the app keeps: the servers, the one open [last] (the app opens on it), the screen each was on
 * last ([places], so opening one goes back there), whether it locks, and notifications. [hidden]: the update
 * whose line on Now was swiped away; [ran]: the version that ran last, to say once that an update went in.
 * Nothing secret: sign-ins are the WebView's cookies.
 */
@Serializable
data class Saved(
    val servers: List<Server> = emptyList(),
    val last: String? = null,
    val places: Map<String, String> = emptyMap(),
    val lock: Boolean = true,
    val notify: Notify = Notify(),
    val hidden: String? = null,
    val ran: String? = null,
)

/** How many colours servers take turns with (the palette itself is in the UI). */
const val SERVER_COLORS = 6

/**
 * The app's state, kept in one small JSON file. A change takes effect at once and is written after, off the
 * caller's thread, one write at a time and always the newest state; the file is replaced whole, so it is never
 * half written. A file that can't be read is kept aside, never written over.
 */
class Store(
    private val file: File,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow(read())
    private val writer = Executors.newSingleThreadExecutor { Thread(it, "store").apply { isDaemon = true } }
    private val waiting = AtomicBoolean(false)

    val saved: StateFlow<Saved> = state.asStateFlow()

    /** Adds a server, or returns the one already at [origin]. */
    fun add(
        name: String,
        origin: String,
    ): Server {
        state.value.servers
            .find { it.origin == origin }
            ?.let { return it }
        val used =
            state.value.servers
                .map { it.color }
                .toSet()
        val color = (0 until SERVER_COLORS).firstOrNull { it !in used } ?: (state.value.servers.size % SERVER_COLORS)
        // A name the person gave is theirs; the suggestion made from the address gives way to the server's own name.
        val suggested = suggestedName(origin)
        val given = name.trim().takeIf { it.isNotEmpty() && it != suggested }
        val server = Server(UUID.randomUUID().toString(), given ?: suggested, origin, color, custom = given != null)
        change { it.copy(servers = it.servers + server) }
        return server
    }

    fun rename(
        id: String,
        name: String,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        change { saved -> saved.copy(servers = saved.servers.map { if (it.id == id) it.copy(name = trimmed, custom = true) else it }) }
    }

    /** The server said what it is called: its name is used unless the person named it here. */
    fun nameFromServer(
        id: String,
        name: String,
    ) {
        val trimmed = name.trim()
        val server = state.value.servers.find { it.id == id } ?: return
        if (trimmed.isEmpty() || server.custom || server.name == trimmed) return
        change { saved -> saved.copy(servers = saved.servers.map { if (it.id == id) it.copy(name = trimmed) else it }) }
    }

    fun remove(id: String) =
        change { saved ->
            saved.copy(
                servers = saved.servers.filterNot { it.id == id },
                last = saved.last.takeUnless { it == id },
                places = saved.places - id,
                notify = saved.notify.copy(off = saved.notify.off - id),
            )
        }

    fun setLast(id: String?) = change { it.copy(last = id) }

    /** The screen a server is on ([route], the part after its address), to open it there next time. */
    fun setPlace(
        id: String,
        route: String,
    ) {
        if (state.value.places[id] != route) change { it.copy(places = it.places + (id to route)) }
    }

    fun hideUpdate(version: String) = change { it.copy(hidden = version) }

    fun setRan(version: String) = change { it.copy(ran = version) }

    fun setLock(on: Boolean) = change { it.copy(lock = on) }

    fun setNotify(edit: (Notify) -> Notify) = change { it.copy(notify = edit(it.notify)) }

    /** Waits until every change so far is on disk. */
    fun flush() {
        writer.submit {}.get()
    }

    private fun change(edit: (Saved) -> Saved) {
        state.update(edit)
        // Changes that come while a write waits are in the state it writes.
        if (waiting.compareAndSet(false, true)) {
            writer.execute {
                waiting.set(false)
                write(state.value)
            }
        }
    }

    private fun read(): Saved {
        if (!file.exists()) return Saved()
        return runCatching { json.decodeFromString<Saved>(file.readText()) }.getOrElse {
            // Kept for whoever can mend it: the servers in it aren't lost to the next change.
            file.renameTo(File(file.path + ".broken-" + System.currentTimeMillis()))
            Saved()
        }
    }

    private fun write(saved: Saved) {
        try {
            file.parentFile?.mkdirs()
            val next = File(file.path + ".next")
            next.writeText(json.encodeToString(saved))
            Files.move(next.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.io.IOException) {
            // A full disk: the state stands, and the next change writes it again.
        }
    }
}
