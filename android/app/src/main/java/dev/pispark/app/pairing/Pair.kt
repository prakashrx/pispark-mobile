package dev.pispark.app.pairing

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL

/** How pairing went. */
enum class Paired { Yes, CodeRefused, Full, Unreachable }

/**
 * Pairs this phone with the server, as PiSpark's own pairing page does (`POST /api/remote/pair`), and keeps the
 * sign-in cookie it answers with in the WebView's cookies, on disk at once, so the server's page opens signed in.
 * The cookie goes only to the server's own origin.
 */
suspend fun pair(
    link: PairingLink,
    device: String,
): Paired =
    withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL("${link.origin}/api/remote/pair").openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                connection.instanceFollowRedirects = false
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                val body =
                    buildJsonObject {
                        put("code", link.code)
                        put("name", device)
                    }
                connection.outputStream.use { it.write(Json.encodeToString(body).toByteArray()) }
                when (connection.responseCode) {
                    201 -> {
                        val cookies = CookieManager.getInstance()
                        connection.headerFields
                            .filterKeys { it.equals("Set-Cookie", ignoreCase = true) }
                            .values
                            .flatten()
                            .forEach { cookies.setCookie(link.origin, it) }
                        cookies.flush()
                        Paired.Yes
                    }

                    409 -> {
                        Paired.Full
                    }

                    else -> {
                        Paired.CodeRefused
                    }
                }
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(Paired.Unreachable)
    }

/** The phone's own name ("Galaxy S21"), as the server lists it among its devices; at most 60 characters. */
fun deviceName(context: Context): String =
    (Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) ?: Build.MODEL)
        .trim()
        .ifEmpty { "Android phone" }
        .take(60)
