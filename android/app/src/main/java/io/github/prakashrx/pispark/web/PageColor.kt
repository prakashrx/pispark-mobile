package io.github.prakashrx.pispark.web

/** Reads the page's background, so the strips behind the system bars match it. */
const val PAGE_BACKGROUND_SCRIPT = "getComputedStyle(document.documentElement).backgroundColor"

/**
 * An opaque ARGB colour from what [PAGE_BACKGROUND_SCRIPT] returns (a JSON string like `"rgb(33, 33, 33)"`);
 * null for anything else, including transparent.
 */
fun parsePageColor(result: String?): Int? {
    val match = Regex("""^"rgba?\((\d+), (\d+), (\d+)(?:, ([\d.]+))?\)"$""").matchEntire(result ?: return null) ?: return null
    val (r, g, b) =
        match.destructured
            .toList()
            .take(3)
            .map { it.toInt() }
    val alpha = match.groupValues[4].ifEmpty { "1" }.toFloat()
    if (alpha < 1f || listOf(r, g, b).any { it > 255 }) return null
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}
