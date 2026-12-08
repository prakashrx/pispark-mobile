package dev.pispark.app.updates

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** A newer release than this app: its [version] and where to download it. */
data class Update(
    val version: String,
    val download: String,
)

private const val LATEST = "https://api.github.com/repos/prakashrx/pispark-mobile/releases/latest"

/** Asks GitHub for the newest release, once; null when there is none newer or it can't be reached. */
suspend fun checkForUpdate(current: String): Update? =
    withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL(LATEST).openConnection() as HttpsURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                if (connection.responseCode != 200) return@runCatching null
                newerRelease(connection.inputStream.bufferedReader().use { it.readText() }, current)
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

@Serializable
private data class Release(
    @SerialName("tag_name") val tag: String,
    @SerialName("html_url") val page: String,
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

/** The release in GitHub's answer when its version (tag `v<major>.<minor>.<patch>`) is newer than [current]. */
fun newerRelease(
    answer: String,
    current: String,
): Update? {
    val release = runCatching { json.decodeFromString<Release>(answer) }.getOrNull() ?: return null
    val offered = versionOf(release.tag) ?: return null
    val have = versionOf(current) ?: return null
    val newer = offered.zip(have).firstOrNull { (a, b) -> a != b }?.let { (a, b) -> a > b } ?: false
    if (!newer) return null
    val apk = release.assets.firstOrNull { it.name.endsWith(".apk") }?.url
    return Update(release.tag.removePrefix("v"), apk ?: release.page)
}
