package io.github.prakashrx.pispark.servers

import java.net.URI

/** Where a server lives ([origin]) and the page to open first ([start]): its home, or pairing for a pairing link. */
data class Address(
    val origin: String,
    val start: String,
)

/**
 * Reads what the person typed or pasted: a server's address (`my-computer.ts.net`) or the pairing link from
 * its QR code (`https://…/pair#CODE`). Only HTTPS, except plain-HTTP loopback when [loopbackHttp] (debug builds).
 * Null when it isn't an address the app can open.
 */
fun parseAddress(
    input: String,
    loopbackHttp: Boolean,
): Address? {
    val text = input.trim()
    if (text.isEmpty() || text.any { it.isWhitespace() }) return null
    val uri = runCatching { URI(if ("://" in text) text else "https://$text") }.getOrNull() ?: return null
    if (uri.userInfo != null) return null
    val origin = originOf(uri) ?: return null
    when (uri.scheme.lowercase()) {
        "https" -> Unit
        "http" -> if (!loopbackHttp || !isLoopback(uri.host)) return null
        else -> return null
    }
    val fragment = uri.rawFragment
    val start = if (uri.rawPath == "/pair" && !fragment.isNullOrEmpty()) "$origin/pair#$fragment" else "$origin/"
    return Address(origin, start)
}

/** `scheme://host[:port]` in lower case, without a default port; null for anything but HTTP(S) with a host. */
fun originOf(uri: URI): String? {
    val scheme = uri.scheme?.lowercase() ?: return null
    val host = uri.host?.lowercase() ?: return null
    if (scheme != "https" && scheme != "http") return null
    val defaultPort = if (scheme == "https") 443 else 80
    val port = if (uri.port == -1 || uri.port == defaultPort) "" else ":${uri.port}"
    return "$scheme://$host$port"
}

/** A name to start from: the first part of the host, so `hydrogen.tail1a4.ts.net` becomes "Hydrogen"; an IP address stays whole. */
fun suggestedName(origin: String): String {
    val host = URI(origin).host
    if (host.startsWith('[') || host.all { it.isDigit() || it == '.' }) return host
    return host.substringBefore('.').replaceFirstChar { it.titlecase() }
}

private fun isLoopback(host: String) = host == "localhost" || host == "127.0.0.1" || host == "[::1]"
