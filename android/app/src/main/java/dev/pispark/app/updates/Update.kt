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
suspend fun checkForUpdate(current: Int): Update? =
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

/**
 * The release in GitHub's answer when it is newer than [current]. A release's tag is `v<major>.<minor>.<n>`,
 * where `n` is its version code (release.yml), so the last number says which is newer.
 */
fun newerRelease(
    answer: String,
    current: Int,
): Update? {
    val release = runCatching { json.decodeFromString<Release>(answer) }.getOrNull() ?: return null
    val code =
        Regex("""^v\d+\.\d+\.(\d+)$""")
            .matchEntire(release.tag)
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull() ?: return null
    if (code <= current) return null
    val apk = release.assets.firstOrNull { it.name.endsWith(".apk") }?.url
    return Update(release.tag.removePrefix("v"), apk ?: release.page)
}
