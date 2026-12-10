package dev.pispark.app.web

import dev.pispark.app.servers.request
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

/** Sends one of PiSpark's commands to the server at [origin], signed in as its page is; true when it took it. Call off the main thread. */
fun sendCommand(
    origin: String,
    command: JsonObject,
): Boolean =
    runCatching {
        request(origin, "/api/commands", 10_000) { connection ->
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(command.toString().toByteArray()) }
            connection.responseCode in 200..299
        }
    }.getOrDefault(false)

/** How long Undo is offered: a Short snackbar's four seconds, and a moment more. */
const val UNDO_MS = 4_500L

private val later = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Sends after [delayMs], in the app's process rather than a screen's, so leaving the screen doesn't drop it; cancel to take it back. */
fun sendLater(
    delayMs: Long,
    send: () -> Unit,
): Job =
    later.launch {
        delay(delayMs)
        send()
    }

/** PiSpark's `seen`: the person has looked at the session, on every device. */
fun seenCommand(session: String) =
    buildJsonObject {
        put("commandId", UUID.randomUUID().toString())
        put("type", "seen")
        put("sessionId", session)
    }
