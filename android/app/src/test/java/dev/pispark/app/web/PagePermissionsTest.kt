package dev.pispark.app.web

import android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE
import android.webkit.PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
import android.webkit.PermissionRequest.RESOURCE_VIDEO_CAPTURE
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class PagePermissionsTest {
    private val origin = "https://hydrogen.ts.net"

    @Test
    fun theServersOwnPagesMayUseTheMicrophone() {
        assertArrayEquals(
            arrayOf(RESOURCE_AUDIO_CAPTURE),
            grantableFor("https://hydrogen.ts.net/", origin, arrayOf(RESOURCE_AUDIO_CAPTURE)),
        )
        assertArrayEquals(
            arrayOf(RESOURCE_AUDIO_CAPTURE),
            grantableFor("https://HYDROGEN.ts.net:443", origin, arrayOf(RESOURCE_AUDIO_CAPTURE)),
        )
    }

    @Test
    fun nothingElseIsGranted() {
        val asked = arrayOf(RESOURCE_VIDEO_CAPTURE, RESOURCE_AUDIO_CAPTURE, RESOURCE_PROTECTED_MEDIA_ID)
        assertArrayEquals(arrayOf(RESOURCE_AUDIO_CAPTURE), grantableFor("https://hydrogen.ts.net/", origin, asked))
        assertArrayEquals(emptyArray<String>(), grantableFor("https://hydrogen.ts.net/", origin, arrayOf(RESOURCE_VIDEO_CAPTURE)))
    }

    @Test
    fun otherPagesGetNothing() {
        listOf("https://example.com/", "https://hydrogen.ts.net:5176/", "http://hydrogen.ts.net/", "not a url")
            .forEach { assertArrayEquals(it, emptyArray<String>(), grantableFor(it, origin, arrayOf(RESOURCE_AUDIO_CAPTURE))) }
    }
}
