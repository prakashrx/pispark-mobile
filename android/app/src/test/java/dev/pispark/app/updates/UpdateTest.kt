package dev.pispark.app.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateTest {
    private fun answer(
        tag: String,
        assets: String = """[{"name":"pispark-$tag.apk","browser_download_url":"https://github.com/x/$tag.apk"}]""",
    ) = """{"tag_name":"$tag","html_url":"https://github.com/x/releases/$tag","assets":$assets,"draft":false}"""

    @Test
    fun aNewerReleaseIsOffered() {
        assertEquals(Update("0.1.7", "https://github.com/x/v0.1.7.apk"), newerRelease(answer("v0.1.7"), current = "0.1.5"))
        // Major and minor count before the patch: 0.5.0 is newer than 0.1.10.
        assertEquals("0.5.0", newerRelease(answer("v0.5.0"), current = "0.1.10")?.version)
        assertEquals("1.0.0", newerRelease(answer("v1.0.0"), current = "0.9.12")?.version)
    }

    @Test
    fun withoutAnApkItOffersTheReleasePage() {
        assertEquals("https://github.com/x/releases/v0.1.7", newerRelease(answer("v0.1.7", "[]"), current = "0.1.1")?.download)
    }

    @Test
    fun theSameOrOlderIsNotOffered() {
        assertNull(newerRelease(answer("v0.5.0"), current = "0.5.0"))
        assertNull(newerRelease(answer("v0.1.10"), current = "0.5.0"))
        assertNull(newerRelease(answer("v0.4.9"), current = "0.5.0"))
    }

    @Test
    fun whatsNewIsTheListInTheReleaseText() {
        val body =
            "Install: open pispark-0.10.0.apk on your phone.\n\n- Swipe a line on Now to clear it\n* Settings, tidied\n-   \n\n" +
                "## What's Changed\n* Polish by @someone in https://github.com/x/pull/14"
        assertEquals(listOf("Swipe a line on Now to clear it", "Settings, tidied"), notesOf(body))
        assertEquals(emptyList<String>(), notesOf(""))
    }

    @Test
    fun anythingUnexpectedIsIgnored() {
        listOf(answer("latest"), answer("v1.2"), answer("v0.1.x"), "{}", "not json", "")
            .forEach { assertNull(it, newerRelease(it, current = "0.1.1")) }
        // A debug build has no release version: nothing is offered.
        assertNull(newerRelease(answer("v0.5.0"), current = "0.1.0-dev"))
    }
}
