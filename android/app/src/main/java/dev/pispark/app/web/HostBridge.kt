package dev.pispark.app.web

import android.net.Uri
import android.webkit.WebView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.pispark.app.BuildConfig
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * The app's side of PiSpark's host contract (PiSpark's `contract/host-bridge.ts`). The page gets one object,
 * `pisparkHost`, and only on its server's own origin, in the main frame: no general JavaScript bridge.
 * The page says hello; the app answers who it is and that it can show its servers; the page then tells the
 * app its name, Now and the screen on view. A server without the contract (an older PiSpark) never says
 * hello, and the app works as before.
 */
const val HOST_CONTRACT = 1
private const val MESSAGE_MAX = 16 * 1024

/** One line of a server's Now. */
@Serializable
data class NowLine(
    val key: String,
    val kind: String,
    val title: String,
    val detail: String,
    val source: String? = null,
    val route: String? = null,
    /** How its session stands now (PiSpark's `SessionState`: "" at rest, "working"…); null from a PiSpark from before. */
    val state: String? = null,
    /** Its source's icon, as a path on its server; null when it has none. */
    val icon: String? = null,
    /** When it happened (ISO 8601). */
    val at: String? = null,
    /** For what waits: how to answer it in a line, when it can be. */
    val answer: LineAnswer? = null,
)

/**
 * How a line that waits is answered without opening it (PiSpark's `LineAnswer`): `confirm` yes or no,
 * `select` one of its [options], `input` a line of text (all by [dialog]), or `reply`, a message to the session.
 */
@Serializable
data class LineAnswer(
    val session: String,
    val kind: String,
    val dialog: String? = null,
    val options: List<String> = emptyList(),
)

/** What a line of Now is about: something asks the person, didn't work, or is new; [Other] from a newer PiSpark. */
enum class LineKind { Waiting, Failed, Away, Other }

val NowLine.lineKind
    get() =
        when (kind) {
            "waiting" -> LineKind.Waiting
            "failed" -> LineKind.Failed
            "away" -> LineKind.Away
            else -> LineKind.Other
        }

/** Its session is still at work: by the state the server says, or for a PiSpark from before, by its words for it. */
val NowLine.busy
    get() =
        state?.let { it in setOf("working", "opening", "stopping", "queued") }
            ?: (detail in setOf("Working", "Opening", "Stopping", "Queued"))

/** How a line that waits is answered in a notification; [Other] from a newer PiSpark, which isn't offered. */
enum class AnswerKind { Confirm, Select, Typed, Other }

val LineAnswer.answerKind
    get() =
        when (kind) {
            "confirm" -> AnswerKind.Confirm
            "select" -> AnswerKind.Select
            "input", "reply" -> AnswerKind.Typed
            else -> AnswerKind.Other
        }

/** What a server's mark shows, and the first lines of its Now. */
@Serializable
data class NowState(
    val waiting: Int = 0,
    val failed: Int = 0,
    val live: Boolean = false,
    val items: List<NowLine> = emptyList(),
    /** What is at work now, newest first; empty from a PiSpark from before. */
    val working: List<NowLine> = emptyList(),
)

/** What a server's page tells the app. */
sealed interface FromPage {
    /** The page is there; [touch]: it says for each touch whether that spot scrolls sideways, so swipes can move between servers. */
    data class Hello(
        val touch: Boolean,
    ) : FromPage

    data class Identity(
        val name: String,
        val version: String,
        val update: String?,
    ) : FromPage

    data class Now(
        val now: NowState,
    ) : FromPage

    data class Where(
        val route: String,
        val title: String = "",
    ) : FromPage

    /** The person pressed the server's name: show the servers. */
    data object Places : FromPage

    /** Open the app's own notification settings. */
    data object NotifySettings : FromPage

    /** A touch began; [sideways]: the spot under it scrolls sideways or takes swipes itself. */
    data class Touch(
        val sideways: Boolean,
    ) : FromPage
}

private val json = Json { ignoreUnknownKeys = true }

/** A message from the page, or null: too large, not JSON, another version, or a type the app doesn't know. */
fun fromPage(text: String): FromPage? {
    if (text.length > MESSAGE_MAX) return null
    val message =
        try {
            json.parseToJsonElement(text).jsonObject
        } catch (_: Exception) {
            return null
        }
    return try {
        if ((message["v"] as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull != HOST_CONTRACT) return null
        when (message.string("type")) {
            "hello" -> {
                FromPage.Hello(touch = (message["can"] as? JsonArray)?.any { (it as? JsonPrimitive)?.content == "touch" } == true)
            }

            "identity" -> {
                val name = message.string("name")?.trim()?.takeIf { it.isNotEmpty() && it.length <= 80 } ?: return null
                FromPage.Identity(name, message.string("version").orEmpty().take(40), message.string("update")?.take(40))
            }

            "now" -> {
                FromPage.Now(json.decodeFromJsonElement<NowState>(message))
            }

            "where" -> {
                message.string("route")?.takeIf { it.startsWith("#/") && it.length <= 512 }?.let {
                    FromPage.Where(
                        it,
                        message
                            .string("title")
                            .orEmpty()
                            .trim()
                            .take(120),
                    )
                }
            }

            "places" -> {
                FromPage.Places
            }

            "settings" -> {
                if (message.string("for") == "notify") FromPage.NotifySettings else null
            }

            "touch" -> {
                (message["sideways"] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull?.let { FromPage.Touch(it) }
            }

            else -> {
                null
            }
        }
    } catch (_: Exception) {
        null
    }
}

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

/** The app's answer to hello: who it is, and what it does in the page's place: its list of servers, notifications, swiping between servers. */
fun hostAnswer(version: String = BuildConfig.VERSION_NAME): String =
    buildJsonObject {
        put("v", HOST_CONTRACT)
        put("type", "host")
        put("name", "PiSpark for Android")
        put("version", version)
        putJsonArray("can") { listOf("places", "notify", "swipe").forEach { add(JsonPrimitive(it)) } }
    }.toString()

/** Asks the page to open one of its own screens (`#/s/<id>`); PiSpark ignores any address it wouldn't make itself. */
fun openMessage(route: String): String =
    buildJsonObject {
        put("v", HOST_CONTRACT)
        put("type", "open")
        put("route", route)
    }.toString()

/** Tells the page what the person calls this server here. */
fun namedMessage(name: String): String =
    buildJsonObject {
        put("v", HOST_CONTRACT)
        put("type", "named")
        put("name", name.take(80))
    }.toString()

/** Hands the page something shared from another app: it starts a new session's draft with it. */
fun shareMessage(text: String): String =
    buildJsonObject {
        put("v", HOST_CONTRACT)
        put("type", "share")
        put("text", text.take(8000))
    }.toString()

/** The way back to a page that said hello; until then, and on a page without the contract, messages go nowhere. */
class PageLink {
    internal var reply: JavaScriptReplyProxy? = null

    /** Opens [route] in the page; false when the page hasn't said hello. */
    fun open(route: String): Boolean {
        val to = reply ?: return false
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return false
        to.postMessage(openMessage(route))
        return true
    }

    /** Says what the person calls this server; false when the page hasn't said hello. */
    fun named(name: String): Boolean = post(namedMessage(name))

    /** Hands the page something shared; false when the page hasn't said hello. */
    fun share(text: String): Boolean = post(shareMessage(text))

    private fun post(message: String): Boolean {
        val to = reply ?: return false
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return false
        to.postMessage(message)
        return true
    }
}

/**
 * Lets the page at [origin] talk to the app, before it loads. Messages from any other origin, or from a
 * frame inside the page, are dropped. Without WebView support for it, the page simply has no host.
 */
fun attachHost(
    webView: WebView,
    origin: String,
    link: PageLink,
    onMessage: (FromPage) -> Unit,
) {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
    WebViewCompat.addWebMessageListener(webView, "pisparkHost", setOf(origin)) {
        _: WebView,
        message: WebMessageCompat,
        source: Uri,
        isMainFrame: Boolean,
        reply: JavaScriptReplyProxy,
        ->
        if (!isMainFrame || "${source.scheme}://${source.authority}" != origin) return@addWebMessageListener
        val heard = message.data?.let(::fromPage) ?: return@addWebMessageListener
        if (heard is FromPage.Hello) {
            link.reply = reply
            reply.postMessage(hostAnswer())
        }
        onMessage(heard)
    }
}
