package dev.pispark.app.servers

import dev.pispark.app.ui.nameHue
import dev.pispark.app.web.NowLine
import dev.pispark.app.web.NowState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class HomeTest {
    private val pc = Server("pc", "PC", "https://pc.example", 0)
    private val hy = Server("hy", "Hydrogen", "https://hy.example", 1)

    private fun line(
        key: String,
        kind: String,
        at: String,
    ) = NowLine(key, kind, key, "", at = at)

    @Test
    fun nowIsEveryServersAsOneNewestFirstAndWhatAsksBeforeWhatFailed() {
        val states =
            mapOf(
                "pc" to
                    ServerState.Known(
                        NowState(
                            items =
                                listOf(
                                    line("pc-fail", "failed", "2026-12-09T10:05:00Z"),
                                    line("pc-ask", "waiting", "2026-12-09T09:00:00Z"),
                                    line("pc-new", "away", "2026-12-09T08:00:00Z"),
                                ),
                            working = listOf(line("pc-busy", "working", "2026-12-09T10:00:00Z")),
                        ),
                    ),
                "hy" to ServerState.Known(NowState(items = listOf(line("hy-ask", "waiting", "2026-12-09T10:00:00Z")))),
            )
        val now = combinedNow(listOf(pc, hy, Server("gone", "Gone", "https://gone.example", 2)), states)
        assertEquals(listOf("hy-ask", "pc-ask", "pc-fail"), now.needs.map { it.line.key })
        assertEquals(listOf(hy, pc, pc), now.needs.map { it.server })
        assertEquals(listOf("pc-busy"), now.working.map { it.line.key })
        assertEquals(listOf("pc-new"), now.away.map { it.line.key })
    }

    @Test
    fun whatWorksIsNotAlsoNewAndWhatIsClearedGoesUntilItChanges() {
        val busy = line("s1", "working", "2026-12-09T10:00:00Z")
        val states =
            mapOf(
                "pc" to
                    ServerState.Known(
                        NowState(
                            items = listOf(line("s1", "away", "2026-12-09T10:00:00Z"), line("s2", "away", "2026-12-09T09:00:00Z")),
                            working = listOf(busy),
                        ),
                    ),
            )
        assertEquals(listOf("s2"), combinedNow(listOf(pc), states).away.map { it.line.key })
        assertEquals(emptyList<String>(), combinedNow(listOf(pc), states, setOf("pc:s2:2026-12-09T09:00:00Z")).away)
        assertEquals(1, combinedNow(listOf(pc), states, setOf("pc:s2:2026-12-09T08:00:00Z")).away.size)
    }

    @Test
    fun appsComeFromWhatEachServerLastSaid() {
        val feed = HostApp("feed", "Feed", "#/app/feed", count = 3)
        val states = mapOf("pc" to ServerState.Known(NowState(), apps = listOf(feed)), "hy" to ServerState.Unreachable)
        assertEquals(listOf(ServerApp(pc, feed)), allApps(listOf(pc, hy), states))
    }

    @Test
    fun agoIsAFewLetters() {
        val now = Instant.parse("2026-12-09T10:00:00Z")
        assertEquals("", ago("2026-12-09T09:59:30Z", now))
        assertEquals("5m", ago("2026-12-09T09:55:00Z", now))
        assertEquals("3h", ago("2026-12-09T07:00:00Z", now))
        assertEquals("2d", ago("2026-12-07T09:00:00Z", now))
        assertNull(ago("yesterday", now))
    }

    @Test
    fun aNameAlwaysGetsTheSameHueAsOnTheServer() {
        // The same hues, in the same order, as PiSpark's nameHue: "Feed" and "feed" are one name.
        assertEquals(nameHue("Feed"), nameHue(" feed "))
    }

    @Test
    fun aServerSaysItsAppsAndWhatWorks() {
        val answer =
            parseServerNow(
                """{"v":1,"name":"PC","version":"0.10.2","waiting":0,"failed":0,"live":true,"items":[],""" +
                    """"working":[{"key":"s","kind":"working","title":"Listings","detail":"Working",""" +
                    """"icon":"/api/agents/l/icon?v=1","at":"2026-12-09T10:00:00Z"}],""" +
                    """"apps":[{"id":"feed","name":"Feed","route":"#/app/feed","count":2,"state":"needs-you"}],"muted":["feed"]}""",
            )!!
        assertEquals(
            "/api/agents/l/icon?v=1",
            answer.now.working
                .single()
                .icon,
        )
        assertEquals(HostApp("feed", "Feed", "#/app/feed", count = 2, state = "needs-you"), answer.apps.single())
        assertEquals(listOf("feed"), answer.muted)
    }
}
