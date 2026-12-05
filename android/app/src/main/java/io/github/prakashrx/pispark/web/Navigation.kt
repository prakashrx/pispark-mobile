package io.github.prakashrx.pispark.web

import io.github.prakashrx.pispark.servers.originOf
import java.net.URI

/** Where a link goes: stays in the server's view, opens in another app (the browser, mail), or nowhere. */
enum class Navigation { InApp, Outside, Blocked }

/** Only the server's own pages stay in the app; other web pages and mail or phone links open outside; anything else is refused. */
fun navigationFor(
    url: String,
    serverOrigin: String,
): Navigation {
    val uri = runCatching { URI(url) }.getOrNull() ?: return Navigation.Blocked
    return when (uri.scheme?.lowercase()) {
        "https", "http" -> if (originOf(uri) == serverOrigin) Navigation.InApp else Navigation.Outside
        "mailto", "tel" -> Navigation.Outside
        else -> Navigation.Blocked
    }
}
