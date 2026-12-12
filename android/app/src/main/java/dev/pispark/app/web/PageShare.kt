package dev.pispark.app.web

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.webkit.WebView
import androidx.core.content.FileProvider
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * The web's share button (`navigator.share`), which Android's WebView leaves out: on the server's own pages it
 * opens Android's share sheet, as Chrome does. Only the standard web API is added, under its own name;
 * nothing PiSpark-specific.
 */
private const val SHARE_SCRIPT = """(() => {
  if (navigator.share || !window.pisparkShare) return;
  const has = (d) => !!d && (d.title != null || d.text != null || d.url != null || (d.files?.length ?? 0) > 0);
  const read = (f) => new Promise((done, fail) => {
    const r = new FileReader();
    r.onload = () => done({ name: f.name, type: f.type, data: r.result.slice(r.result.indexOf(",") + 1) });
    r.onerror = () => fail(r.error);
    r.readAsDataURL(f);
  });
  navigator.canShare = (d) => has(d);
  navigator.share = async (d) => {
    if (!has(d)) throw new TypeError("Nothing to share");
    const files = await Promise.all([...(d.files ?? [])].map(read));
    window.pisparkShare.postMessage(JSON.stringify({
      title: d.title == null ? null : String(d.title),
      text: d.text == null ? null : String(d.text),
      url: d.url == null ? null : new URL(String(d.url), location.href).href,
      files,
    }));
  };
})();"""

/** Larger than this (about 75 MB of files) is not shared. */
private const val SHARE_MAX = 100_000_000

@Serializable
data class SharedFile(
    val name: String,
    val type: String = "",
    val data: String,
)

@Serializable
data class Shared(
    val title: String? = null,
    val text: String? = null,
    val url: String? = null,
    val files: List<SharedFile> = emptyList(),
)

private val json = Json { ignoreUnknownKeys = true }

/** What a page asks to share, or null: too large, or not a share. */
fun sharedOf(message: String): Shared? {
    if (message.length > SHARE_MAX) return null
    return runCatching { json.decodeFromString<Shared>(message) }.getOrNull()
}

/** One type that covers [types]: the same type, the same kind (`image/png` and `image/jpeg` are `image/` + `*`), or any. */
fun commonType(types: List<String>): String {
    val known = types.map { it.ifBlank { "application/octet-stream" } }.distinct()
    known.singleOrNull()?.let { return it }
    return known
        .map { it.substringBefore('/') }
        .distinct()
        .singleOrNull()
        ?.let { "$it/*" } ?: "*/*"
}

/** The text that goes with a share: its text and its link, as Chrome sends them. */
fun sharedText(shared: Shared): String? = listOfNotNull(shared.text, shared.url).joinToString("\n").ifEmpty { null }

/** Adds the share button to the server's own pages, before they load. Without WebView support, pages have none, as before. */
fun attachShare(
    webView: WebView,
    origin: String,
) {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
    WebViewCompat.addDocumentStartJavaScript(webView, SHARE_SCRIPT, setOf(origin))
    WebViewCompat.addWebMessageListener(webView, "pisparkShare", setOf(origin)) { view, message, source, isMainFrame, _ ->
        if (!isMainFrame || "${source.scheme}://${source.authority}" != origin) return@addWebMessageListener
        message.data?.let(::sharedOf)?.let { share(view.context, it) }
    }
}

/** Opens Android's share sheet with [shared]; its files are written to the app's cache, replacing the last share's. */
private fun share(
    context: Context,
    shared: Shared,
) {
    val folder = File(context.cacheDir, "shared").apply { deleteRecursively() }
    val uris =
        shared.files.mapIndexedNotNull { index, file ->
            val bytes = runCatching { Base64.decode(file.data, Base64.DEFAULT) }.getOrNull() ?: return@mapIndexedNotNull null
            val name = File(file.name).name.ifBlank { "file" }
            val written = File(File(folder, "$index").apply { mkdirs() }, name).apply { writeBytes(bytes) }
            FileProvider.getUriForFile(context, "${context.packageName}.files", written)
        }
    val text = sharedText(shared)
    val intent =
        when (uris.size) {
            0 -> {
                Intent(Intent.ACTION_SEND).setType("text/plain")
            }

            1 -> {
                Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
            }

            else -> {
                Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList<Uri>(uris))
            }
        }
    if (uris.isNotEmpty()) {
        intent.type = commonType(shared.files.map { it.type })
        intent.clipData = ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } else if (text == null) {
        return
    }
    text?.let { intent.putExtra(Intent.EXTRA_TEXT, it) }
    shared.title?.let { intent.putExtra(Intent.EXTRA_TITLE, it) }
    context.startActivity(Intent.createChooser(intent, shared.title))
}
