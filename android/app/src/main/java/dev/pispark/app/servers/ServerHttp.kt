package dev.pispark.app.servers

import android.webkit.CookieManager
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** How a request to a server went: its answer, or why there is none. */
sealed interface Reply<out T> {
    data class Ok<T>(
        val value: T,
    ) : Reply<T>

    /** It answered, but not to this phone's sign-in (401, 403): it needs pairing again. */
    data object SignedOut : Reply<Nothing>

    /** No answer: off, out of reach, too slow, or an answer the app can't use. */
    data object Unreachable : Reply<Nothing>
}

/** What a status code says about the phone's sign-in. */
fun signedOut(status: Int) = status == 401 || status == 403

/**
 * A request to one of the person's servers at [origin], signed in as its page is: its cookie goes only to its
 * own origin, and redirects are never followed (a server's API doesn't redirect). Call off the main thread;
 * [use] runs with the open connection, which is closed after.
 */
fun <T> request(
    origin: String,
    path: String,
    timeoutMs: Int,
    use: (HttpURLConnection) -> T,
): T {
    val connection = URL("$origin$path").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = timeoutMs
        connection.readTimeout = timeoutMs
        connection.instanceFollowRedirects = false
        CookieManager.getInstance().getCookie(origin)?.let { connection.setRequestProperty("Cookie", it) }
        return use(connection)
    } finally {
        connection.disconnect()
    }
}

/** A GET whose answer is at most [max] bytes, read as text by [read]: Ok, SignedOut, or Unreachable for anything else. */
fun <T> getText(
    origin: String,
    path: String,
    max: Int,
    timeoutMs: Int = 5_000,
    read: (String) -> T?,
): Reply<T> =
    runCatching {
        request(origin, path, timeoutMs) { connection ->
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            when {
                signedOut(status) -> {
                    Reply.SignedOut
                }

                status != 200 -> {
                    Reply.Unreachable
                }

                else -> {
                    connection.inputStream
                        .use { readAtMost(it, max) }
                        ?.let { read(it.decodeToString()) }
                        ?.let { Reply.Ok(it) }
                        ?: Reply.Unreachable
                }
            }
        }
    }.getOrDefault(Reply.Unreachable)

/** All of a stream when it is at most [max] bytes; null when it is more. */
fun readAtMost(
    input: InputStream,
    max: Int,
): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val read = input.read(buffer)
        if (read < 0) return out.toByteArray()
        out.write(buffer, 0, read)
        if (out.size() > max) return null
    }
}
