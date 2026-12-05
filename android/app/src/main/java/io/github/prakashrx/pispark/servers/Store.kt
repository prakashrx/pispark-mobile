package io.github.prakashrx.pispark.servers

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

/** A PiSpark server on the list. [color] picks its colour from [SERVER_COLORS]. */
@Serializable
data class Server(
    val id: String,
    val name: String,
    val origin: String,
    val color: Int,
)

/**
 * Everything the app keeps: the servers, the one open [last] (the app opens on it), and whether it locks.
 * Nothing secret: sign-ins are the WebView's cookies.
 */
@Serializable
data class Saved(
    val servers: List<Server> = emptyList(),
    val last: String? = null,
    val lock: Boolean = true,
)

/** How many colours servers take turns with (the palette itself is in the UI). */
const val SERVER_COLORS = 6

/** The app's state, kept in one small JSON file and replaced whole on every change, so it is never half written. */
class Store(
    private val file: File,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow(read())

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
        val server = Server(UUID.randomUUID().toString(), name.trim().ifEmpty { suggestedName(origin) }, origin, color)
        change { it.copy(servers = it.servers + server) }
        return server
    }

    fun rename(
        id: String,
        name: String,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        change { saved -> saved.copy(servers = saved.servers.map { if (it.id == id) it.copy(name = trimmed) else it }) }
    }

    fun remove(id: String) =
        change { saved ->
            saved.copy(servers = saved.servers.filterNot { it.id == id }, last = saved.last.takeUnless { it == id })
        }

    fun setLast(id: String?) = change { it.copy(last = id) }

    fun setLock(on: Boolean) = change { it.copy(lock = on) }

    private fun change(edit: (Saved) -> Saved) {
        state.update(edit)
        write(state.value)
    }

    private fun read(): Saved =
        runCatching { json.decodeFromString<Saved>(file.readText()) }
            .getOrDefault(Saved())

    private fun write(saved: Saved) {
        file.parentFile?.mkdirs()
        val next = File(file.path + ".next")
        next.writeText(json.encodeToString(saved))
        Files.move(next.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}
