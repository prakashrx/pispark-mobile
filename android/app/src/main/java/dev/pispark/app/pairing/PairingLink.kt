package dev.pispark.app.pairing

import dev.pispark.app.servers.parseAddress
import java.net.URI
import java.net.URLDecoder

/** What a PiSpark pairing code says: the server's [origin], the one-time [code], and the server's [name] when given. */
data class PairingLink(
    val origin: String,
    val code: String,
    val name: String?,
)

private val CODE = Regex("^\\d{6}$")

/**
 * Reads a scanned code. PiSpark's pairing QR is `https://host/pair#code=123456&name=Hydrogen`; one from before
 * carries the code alone (`#123456`). The address follows [parseAddress]'s rules (HTTPS only, loopback HTTP
 * only when [loopbackHttp]). Null for anything else, so a stray QR code never opens anything.
 */
fun parsePairingLink(
    text: String,
    loopbackHttp: Boolean,
): PairingLink? {
    val address = parseAddress(text, loopbackHttp) ?: return null
    val uri = runCatching { URI(text.trim()) }.getOrNull() ?: return null
    if (uri.rawPath != "/pair") return null
    val fragment = uri.rawFragment ?: return null
    if (CODE.matches(fragment)) return PairingLink(address.origin, fragment, null)
    val fields =
        fragment
            .split('&')
            .mapNotNull { part ->
                val key = part.substringBefore('=', "")
                if (key.isEmpty()) null else key to runCatching { URLDecoder.decode(part.substringAfter('='), "UTF-8") }.getOrNull()
            }.toMap()
    val code = fields["code"]?.takeIf { CODE.matches(it) } ?: return null
    val name = fields["name"]?.trim()?.takeIf { it.isNotEmpty() }?.take(60)
    return PairingLink(address.origin, code, name)
}
