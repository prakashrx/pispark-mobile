package dev.pispark.app.servers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenPagesTest {
    private fun server(id: String) = Server(id, id, "https://$id.example", 0)

    private val a = server("a")
    private val b = server("b")
    private val c = server("c")
    private val d = server("d")

    @Test
    fun aServerOpensWhereItWasLastOrOnTheScreenAskedForOrItsPairingLink() {
        assertEquals("https://a.example/", OpenPages().show(a)[a.id]?.start)
        assertEquals("https://a.example/#/s/1", OpenPages().show(a, place = "#/s/1")[a.id]?.start)
        assertEquals("https://a.example/#/s/2", OpenPages().show(a, route = "#/s/2", place = "#/s/1")[a.id]?.start)
        assertEquals("https://a.example/pair#code=1", OpenPages().show(a, start = "https://a.example/pair#code=1")[a.id]?.start)
    }

    @Test
    fun aLoadedServerIsAskedToShowTheScreenAndKeepsWhereItOpened() {
        val open = OpenPages().show(a).show(a, route = "#/s/9")
        assertEquals("https://a.example/", open[a.id]?.start)
        assertEquals("#/s/9", open[a.id]?.go)
        assertNull(open.gone(a.id)[a.id]?.go)
    }

    @Test
    fun theLatestFewStayLoadedLatestFirst() {
        val open =
            OpenPages()
                .show(a)
                .show(b)
                .show(c)
                .show(a)
                .show(d)
        assertEquals(listOf("d", "a", "c"), open.pages.map { it.id })
    }

    @Test
    fun aServerRemovedTakesItsPageAndWhatItHeld() {
        val open =
            OpenPages()
                .show(a)
                .show(b)
                .shared(a.id, "text")
                .touch(a.id, true)
                .at(a.id, "#/")
        assertEquals(OpenPage("a", "https://a.example/", share = "text", where = "#/", touch = true), open[a.id])
        assertEquals(listOf("b"), open.keeping(listOf(b)).pages.map { it.id })
        assertEquals(open, open.keeping(listOf(a, b)))
    }
}
