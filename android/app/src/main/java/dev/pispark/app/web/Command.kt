package dev.pispark.app.web

import dev.pispark.app.servers.request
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

/** PiSpark's `seen`: the person has looked at the session, on every device. */
fun seenCommand(session: String) =
    buildJsonObject {
        put("commandId", UUID.randomUUID().toString())
        put("type", "seen")
        put("sessionId", session)
    }
