package dev.pispark.app.web

import dev.pispark.app.servers.parseServerNow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HostBridgeTest {
    @Test
    fun readsWhatThePageSays() {
        assertEquals(FromPage.Hello(touch = false), fromPage("""{"v":1,"type":"hello","app":"pispark","version":"0.10.2"}"""))
        assertEquals(
            FromPage.Hello(touch = true),
            fromPage("""{"v":1,"type":"hello","app":"pispark","version":"0.10.3","can":["touch"]}"""),
        )
        assertEquals(FromPage.Touch(sideways = true), fromPage("""{"v":1,"type":"touch","sideways":true}"""))
        assertEquals(FromPage.NotifySettings, fromPage("""{"v":1,"type":"settings","for":"notify"}"""))
        assertNull(fromPage("""{"v":1,"type":"touch","sideways":"yes"}"""))
        assertNull(fromPage("""{"v":1,"type":"settings","for":"camera"}"""))
        assertEquals(
            FromPage.Identity("Hydrogen", "0.10.2", null),
            fromPage("""{"v":1,"type":"identity","name":" Hydrogen ","version":"0.10.2"}"""),
        )
        val now =
            fromPage(
                """{"v":1,"type":"now","waiting":1,"failed":0,"live":true,"items":[{"key":"a","kind":"waiting","title":"Fix login",""" +
                    """"detail":"Postgres or SQLite?","route":"#/s/a","extra":1}]}""",
            ) as FromPage.Now
        assertEquals(1, now.now.waiting)
        assertTrue(now.now.live)
        assertEquals(
            "#/s/a",
            now.now.items
                .single()
                .route,
        )
        assertEquals(FromPage.Where("#/s/a", "Fix login"), fromPage("""{"v":1,"type":"where","route":"#/s/a","title":"Fix login"}"""))
        assertEquals(FromPage.Places, fromPage("""{"v":1,"type":"places"}"""))
    }

    @Test
    fun ignoresWhatItDoesNotKnow() {
        listOf(
            """{"v":2,"type":"hello"}""",
            """{"v":"1","type":"hello"}""",
            """{"v":1,"type":"eval","code":"x"}""",
            """{"v":1,"type":"identity","name":""}""",
            """{"v":1,"type":"where","route":"https://elsewhere.example/"}""",
            """{"v":1,"type":"now","waiting":"many"}""",
            """[1,2]""",
            "not json",
            "x".repeat(17 * 1024),
        ).forEach { assertNull(it, fromPage(it)) }
    }

    @Test
    fun answersWhoItIsAndWhatItDoesInThePagesPlace() {
        assertEquals(
            """{"v":1,"type":"host","name":"PiSpark for Android","version":"0.1.9","can":["places","notify","swipe"]}""",
            hostAnswer("0.1.9"),
        )
        assertEquals("""{"v":1,"type":"named","name":"Hydrogen Dev"}""", namedMessage("Hydrogen Dev"))
    }

    @Test
    fun readsAServersNowOnlyWhenItIsThisContract() {
        val answer = parseServerNow("""{"v":1,"name":"Hydrogen","version":"0.10.2","waiting":2,"failed":0,"live":false,"items":[]}""")
        assertEquals("Hydrogen", answer?.name)
        assertEquals(2, answer?.now?.waiting)
        assertNull(parseServerNow("""{"v":2,"name":"Hydrogen"}"""))
        assertNull(parseServerNow("<html>"))
    }
}
