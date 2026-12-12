package dev.pispark.app.web

import android.Manifest
import android.webkit.PermissionRequest
import dev.pispark.app.servers.originOf
import java.net.URI

/**
 * What a page may use of the phone, as a browser lets a site: the server's own pages may ask for the microphone,
 * the camera and the location, and Android asks the person the first time. Any other page gets nothing, and
 * nothing else (protected media, say) is granted.
 */
private val DEVICES =
    mapOf(
        PermissionRequest.RESOURCE_AUDIO_CAPTURE to Manifest.permission.RECORD_AUDIO,
        PermissionRequest.RESOURCE_VIDEO_CAPTURE to Manifest.permission.CAMERA,
    )

/** Android's permissions for the location; either one is enough (the person may choose "approximate"). */
val LOCATION = arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)

/** Whether [pageOrigin] is the server's own. */
fun isOwnPage(
    pageOrigin: String,
    serverOrigin: String,
) = runCatching { originOf(URI(pageOrigin)) }.getOrNull() == serverOrigin

/** Of the [resources] a page asks for, those it may have. */
fun grantableFor(
    pageOrigin: String,
    serverOrigin: String,
    resources: Array<String>,
): Array<String> = if (isOwnPage(pageOrigin, serverOrigin)) resources.filter { it in DEVICES }.toTypedArray() else emptyArray()

/** The Android permission each of [resources] needs. */
fun permissionsFor(resources: Array<String>): Array<String> = resources.mapNotNull { DEVICES[it] }.distinct().toTypedArray()
