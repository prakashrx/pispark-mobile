package dev.pispark.app.web

import android.webkit.PermissionRequest
import dev.pispark.app.servers.originOf
import java.net.URI

/**
 * What a page may use of the phone: only the microphone, and only for the server's own pages. Anything else a page asks
 * for (the camera, protected media) is refused; photos and files go through Android's own picker instead.
 */
fun grantableFor(
    pageOrigin: String,
    serverOrigin: String,
    resources: Array<String>,
): Array<String> {
    val own = runCatching { originOf(URI(pageOrigin)) }.getOrNull() == serverOrigin
    return if (own) resources.filter { it == PermissionRequest.RESOURCE_AUDIO_CAPTURE }.toTypedArray() else emptyArray()
}
