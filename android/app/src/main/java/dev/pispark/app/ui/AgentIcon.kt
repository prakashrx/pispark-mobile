package dev.pispark.app.ui

import android.webkit.CookieManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.svg.SvgDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

private const val ICON_MAX = 256 * 1024

/** Icons read lately, by their address: an icon's address changes with it, so a kept one is never stale. */
private val kept =
    object : LinkedHashMap<String, ByteArray>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?) = size > 64
    }

/** An icon from a server, signed in as its page is (its cookie goes only to its own origin); null when it can't be read. */
suspend fun fetchIcon(
    origin: String,
    path: String,
): ByteArray? {
    val address = "$origin$path"
    synchronized(kept) { kept[address] }?.let { return it }
    return withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL(address).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 5_000
                connection.readTimeout = 5_000
                connection.instanceFollowRedirects = false
                CookieManager.getInstance().getCookie(origin)?.let { connection.setRequestProperty("Cookie", it) }
                if (connection.responseCode != 200 || connection.contentLengthLong > ICON_MAX) return@runCatching null
                connection.inputStream.use { readAtMost(it, ICON_MAX) }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()?.also { synchronized(kept) { kept[address] = it } }
    }
}

/** All of a stream when it is at most [max] bytes; null when it is more. */
private fun readAtMost(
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

/**
 * An app's or an agent's icon, as PiSpark draws it: its own picture, square art the tile rounds, or its
 * initial on a tile in its own hue; with no [name] (a session of no one in particular), a quiet empty tile.
 * Decorative: the words beside it carry the meaning.
 */
@Composable
fun AgentIcon(
    origin: String,
    path: String?,
    name: String?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(size * 0.3f)
    val bytes by produceState<ByteArray?>(null, origin, path) { value = path?.let { fetchIcon(origin, it) } }
    val context = LocalContext.current
    Box(modifier.size(size).clip(shape), contentAlignment = Alignment.Center) {
        val picture = bytes
        if (picture != null) {
            AsyncImage(
                model =
                    ImageRequest
                        .Builder(context)
                        .data(picture)
                        .memoryCacheKey("$origin$path")
                        .decoderFactory(SvgDecoder.Factory())
                        .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )
        } else if (name.isNullOrBlank()) {
            Box(Modifier.size(size).background(MaterialTheme.colorScheme.surfaceContainerHigh))
        } else {
            val hue = nameHue(name)
            Box(
                Modifier.size(size).background(Color.hsl(hue, 0.35f, 0.24f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    name
                        .trim()
                        .firstOrNull()
                        ?.uppercase()
                        .orEmpty(),
                    color = Color.hsl(hue, 0.7f, 0.75f),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (size.value * 0.42f).sp,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

private val HUES = floatArrayOf(250f, 160f, 25f, 300f, 200f, 45f, 340f, 120f)

/** A steady hue for a name, as PiSpark's `nameHue`: the same name always gets the same colour. */
fun nameHue(name: String): Float {
    var hash = 0L
    name
        .trim()
        .lowercase()
        .codePoints()
        .forEach { hash = (hash * 31 + it) and 0xFFFFFFFFL }
    return HUES[(hash % HUES.size).toInt()]
}

/** The default size of a line's icon. */
val LineIcon = 40.dp
