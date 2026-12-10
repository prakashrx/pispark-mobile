package dev.pispark.app.updates

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** A release of this app: its [version], where to download it, and what's new in it ([notes], one line each). */
data class Update(
    val version: String,
    val download: String,
    val notes: List<String> = emptyList(),
)

private const val LATEST = "https://api.github.com/repos/prakashrx/pispark-mobile/releases/latest"

/** Asks GitHub for the newest release, once; null when it can't be reached. */
suspend fun latestRelease(): Update? =
    withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL(LATEST).openConnection() as HttpsURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                if (connection.responseCode != 200) return@runCatching null
                release(connection.inputStream.bufferedReader().use { it.readText() })
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

@Serializable
private data class Release(
    @SerialName("tag_name") val tag: String,
    @SerialName("html_url") val page: String,
    val body: String? = null,
    val assets: List<Asset> = emptyList(),
)

@Serializable
private data class Asset(
    val name: String,
    @SerialName("browser_download_url") val url: String,
)

private val json = Json { ignoreUnknownKeys = true }

/** A version's numbers, major.minor.patch; null for anything else (a debug build's "0.1.0-dev"). */
fun versionOf(text: String): List<Int>? =
    Regex("""^v?(\d+)\.(\d+)\.(\d+)$""")
        .matchEntire(text)
        ?.groupValues
        ?.drop(1)
        ?.map { it.toIntOrNull() ?: return null }

/** The release in GitHub's answer, when its tag is a version (`v<major>.<minor>.<patch>`). */
fun release(answer: String): Update? {
    val release = runCatching { json.decodeFromString<Release>(answer) }.getOrNull() ?: return null
    versionOf(release.tag) ?: return null
    val apk = release.assets.firstOrNull { it.name.endsWith(".apk") }?.url
    return Update(release.tag.removePrefix("v"), apk ?: release.page, notesOf(release.body.orEmpty()))
}

/** What's new, from a release's text: its list, one line per item ("- " or "* "); the rest is for GitHub's page. */
fun notesOf(body: String): List<String> =
    body
        .lines()
        .map { it.trim() }
        .takeWhile { !it.startsWith("## What's Changed") }
        .filter { it.startsWith("- ") || it.startsWith("* ") }
        .map { it.drop(2).trim() }
        .filter { it.isNotEmpty() }

/** Whether [offered] is a newer version than [current]; never for a version that isn't major.minor.patch (a debug build's). */
fun isNewer(
    offered: String,
    current: String,
): Boolean {
    val a = versionOf(offered) ?: return false
    val b = versionOf(current) ?: return false
    return a.zip(b).firstOrNull { (x, y) -> x != y }?.let { (x, y) -> x > y } ?: false
}

/** The release in GitHub's answer when it is newer than [current]. */
fun newerRelease(
    answer: String,
    current: String,
): Update? = release(answer)?.takeIf { isNewer(it.version, current) }
