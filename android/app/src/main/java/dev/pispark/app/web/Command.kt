package dev.pispark.app.web

import android.webkit.CookieManager
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** Sends one of PiSpark's commands to the server at [origin], signed in as its page is; true when it took it. Call off the main thread. */
fun sendCommand(
    origin: String,
    command: JsonObject,
): Boolean =
    runCatching {
        val connection = URL("$origin/api/commands").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.instanceFollowRedirects = false
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            CookieManager.getInstance().getCookie(origin)?.let { connection.setRequestProperty("Cookie", it) }
            connection.outputStream.use { it.write(command.toString().toByteArray()) }
            connection.responseCode in 200..299
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(false)

/** PiSpark's `seen`: the person has looked at the session, on every device. */
fun seenCommand(session: String) =
    buildJsonObject {
        put("commandId", UUID.randomUUID().toString())
        put("type", "seen")
        put("sessionId", session)
    }
