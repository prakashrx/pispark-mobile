package dev.pispark.app.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageShareTest {
    @Test
    fun readsWhatThePageShares() {
        val shared =
            sharedOf(
                """{"title":"T","text":"hi","url":"https://a.b/","files":[{"name":"x.png","type":"image/png","data":"AAEC"}],"more":1}""",
            )
        assertEquals(Shared("T", "hi", "https://a.b/", listOf(SharedFile("x.png", "image/png", "AAEC"))), shared)
        assertEquals(Shared(text = "hi"), sharedOf("""{"text":"hi","title":null}"""))
    }

    @Test
    fun refusesWhatIsNotAShare() {
        assertNull(sharedOf("not json"))
        assertNull(sharedOf("""{"files":[{"name":"x"}]}"""))
        assertNull(sharedOf("x".repeat(100_000_001)))
    }

    @Test
    fun oneTypeCoversTheFiles() {
        assertEquals("image/png", commonType(listOf("image/png", "image/png")))
        assertEquals("image/*", commonType(listOf("image/png", "image/jpeg")))
        assertEquals("*/*", commonType(listOf("image/png", "text/plain")))
        assertEquals("application/octet-stream", commonType(listOf("")))
    }

    @Test
    fun textAndLinkGoTogether() {
        assertEquals("hi\nhttps://a.b/", sharedText(Shared(text = "hi", url = "https://a.b/")))
        assertNull(sharedText(Shared(title = "T")))
    }
}
