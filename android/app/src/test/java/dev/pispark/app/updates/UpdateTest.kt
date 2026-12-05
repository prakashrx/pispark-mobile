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
        assertEquals(Update("0.1.7", "https://github.com/x/v0.1.7.apk"), newerRelease(answer("v0.1.7"), current = 5))
    }

    @Test
    fun withoutAnApkItOffersTheReleasePage() {
        assertEquals("https://github.com/x/releases/v0.1.7", newerRelease(answer("v0.1.7", "[]"), current = 1)?.download)
    }

    @Test
    fun theSameOrOlderIsNotOffered() {
        assertNull(newerRelease(answer("v0.1.5"), current = 5))
        assertNull(newerRelease(answer("v0.1.4"), current = 5))
    }

    @Test
    fun anythingUnexpectedIsIgnored() {
        listOf(answer("latest"), answer("v1.2"), answer("v0.1.x"), "{}", "not json", "")
            .forEach { assertNull(it, newerRelease(it, current = 1)) }
    }
}
