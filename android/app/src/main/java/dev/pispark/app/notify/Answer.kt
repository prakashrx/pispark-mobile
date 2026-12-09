package dev.pispark.app.notify

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.webkit.CookieManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import dev.pispark.app.PiSparkApp
import dev.pispark.app.web.LineAnswer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

private const val ORIGIN = "dev.pispark.app.ORIGIN"
private const val SESSION = "dev.pispark.app.SESSION"
private const val DIALOG = "dev.pispark.app.DIALOG"
private const val YES = "dev.pispark.app.YES"
private const val TEXT = "dev.pispark.app.TEXT"
private const val NOTIFICATION = "dev.pispark.app.NOTIFICATION"

/** Where a typed answer is found in what the notification hands back. */
const val TYPED = "dev.pispark.app.TYPED"

/** The answer a notification's action sends: a fixed [value] (yes, no, an option), or what is typed when it has none. */
fun answerIntent(
    context: Context,
    origin: String,
    answer: LineAnswer,
    value: Any?,
    notification: Int,
    request: Int,
): PendingIntent {
    val intent =
        Intent(context, AnswerReceiver::class.java)
            .putExtra(ORIGIN, origin)
            .putExtra(SESSION, answer.session)
            .putExtra(NOTIFICATION, notification)
            .apply {
                answer.dialog?.let { putExtra(DIALOG, it) }
                when (value) {
                    is Boolean -> putExtra(YES, value)
                    is String -> putExtra(TEXT, value)
                }
            }
    // A typed answer is written into the intent by Android, so that one must stay mutable.
    val flags = if (value == null) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
    return PendingIntent.getBroadcast(context, request, intent, flags or PendingIntent.FLAG_UPDATE_CURRENT)
}

/** A question answered from its notification: sent to its server as the person, then the notification goes. */
class AnswerReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val origin = intent.getStringExtra(ORIGIN) ?: return
        val session = intent.getStringExtra(SESSION) ?: return
        // Only to a server the person added: a stale or stray intent sends nothing elsewhere.
        val store = (context.applicationContext as PiSparkApp).store
        if (store.saved.value.servers
                .none { it.origin == origin }
        ) {
            return
        }
        val dialog = intent.getStringExtra(DIALOG)
        val value: Any? =
            if (intent.hasExtra(YES)) {
                intent.getBooleanExtra(YES, false)
            } else {
                intent.getStringExtra(TEXT)
            } ?: RemoteInput
                .getResultsFromIntent(intent)
                ?.getCharSequence(TYPED)
                ?.toString()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        if (value == null) return
        val notification = intent.getIntExtra(NOTIFICATION, 0)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (sendAnswer(origin, session, dialog, value)) NotificationManagerCompat.from(context).cancel(notification)
            } finally {
                pending.finish()
            }
        }
    }
}

/** The answer as PiSpark's own command: `answer` for a question, `start` (a message) for what was raised. */
fun answerCommand(
    session: String,
    dialog: String?,
    value: Any,
    id: String = UUID.randomUUID().toString(),
) = buildJsonObject {
    put("commandId", id)
    put("sessionId", session)
    if (dialog != null) {
        put("type", "answer")
        put("dialogId", dialog)
        put("value", if (value is Boolean) JsonPrimitive(value) else JsonPrimitive(value.toString()))
    } else {
        put("type", "start")
        put("text", value.toString())
    }
}

private fun sendAnswer(
    origin: String,
    session: String,
    dialog: String?,
    value: Any,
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
            connection.outputStream.use { it.write(answerCommand(session, dialog, value).toString().toByteArray()) }
            connection.responseCode in 200..299
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(false)
