package dev.pispark.app.servers

import android.webkit.CookieManager
import dev.pispark.app.web.HOST_CONTRACT
import dev.pispark.app.web.NowLine
import dev.pispark.app.web.NowState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/** A server's own answer to `GET /api/now` (PiSpark's `ServerNow`): who it is, and its Now. */
@Serializable
data class ServerNow(
    val v: Int,
    val name: String,
    val version: String = "",
    val update: String? = null,
    val waiting: Int = 0,
    val failed: Int = 0,
    val live: Boolean = false,
    val items: List<NowLine> = emptyList(),
    val working: List<NowLine> = emptyList(),
    val apps: List<HostApp> = emptyList(),
    /** Apps whose news never notifies, on every device. */
    val muted: List<String> = emptyList(),
) {
    val now get() = NowState(waiting, failed, live, items, working)
}

/** An app on a server (PiSpark's `HostApp`). */
@Serializable
data class HostApp(
    val id: String,
    val name: String,
    /** Where it opens, as the page's address. */
    val route: String,
    /** Its icon, as a path on its server. */
    val icon: String? = null,
    /** Its notes not seen yet. */
    val count: Int = 0,
    /** How it stands ("" at rest). */
    val state: String = "",
)

private val json = Json { ignoreUnknownKeys = true }
private const val ANSWER_MAX = 64 * 1024

/** The answer when it is this contract's and small; null otherwise. */
fun parseServerNow(answer: String): ServerNow? =
    answer
        .takeIf { it.length <= ANSWER_MAX }
        ?.let { runCatching { json.decodeFromString<ServerNow>(it) }.getOrNull() }
        ?.takeIf { it.v == HOST_CONTRACT }

/**
 * Asks a server that is not on screen what is for the person, signed in as its page is (its cookie goes
 * only to its own origin). Null when it can't be reached, isn't paired, or is a PiSpark from before.
 */
suspend fun fetchNow(origin: String): ServerNow? =
    withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL("$origin/api/now").openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 5_000
                connection.readTimeout = 5_000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Accept", "application/json")
                CookieManager.getInstance().getCookie(origin)?.let { connection.setRequestProperty("Cookie", it) }
                if (connection.responseCode != 200) return@runCatching null
                parseServerNow(connection.inputStream.bufferedReader().use { it.readText() })
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }
