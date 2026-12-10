package dev.pispark.app.notify

import dev.pispark.app.servers.Notify
import dev.pispark.app.web.NowLine
import org.junit.Assert.assertEquals
import org.junit.Test

class ToldTest {
    private fun line(
        key: String,
        kind: String,
        state: String? = "",
        route: String? = null,
    ) = NowLine(key, kind, key, "", route = route, state = state)

    private val all = Notify(on = true, finished = true)

    private fun told(
        now: List<NowLine>,
        notify: Notify = all,
        muted: List<String> = emptyList(),
        before: Set<String> = emptySet(),
        earlier: Set<String>? = emptySet(),
    ) = toldLines(now, notify, muted, before, earlier).map { it.key }

    @Test
    fun whatAsksAndWhatFailedAreToldAsTheSettingsSay() {
        val now = listOf(line("ask", "waiting"), line("bad", "failed"), line("new", "something new"))
        assertEquals(listOf("ask", "bad"), told(now))
        assertEquals(listOf("bad"), told(now, Notify(on = true, waiting = false)))
    }

    @Test
    fun aFinishedSessionIsToldOnceItStopsAndOnlyAsNews() {
        val working = line("s", "away", state = "working")
        val done = line("s", "away")
        assertEquals(emptyList<String>(), told(listOf(working)))
        // Heard while it worked, so its finishing is news.
        assertEquals(listOf("s"), told(listOf(done), earlier = heardKeys(listOf(working))))
        // Finished before the app was listening: quiet.
        assertEquals(emptyList<String>(), told(listOf(done), earlier = null))
        // Finished and heard already: quiet, unless it is shown already (its words may change).
        assertEquals(emptyList<String>(), told(listOf(done), earlier = setOf("s")))
        assertEquals(listOf("s"), told(listOf(done), before = setOf("s"), earlier = setOf("s")))
    }

    @Test
    fun aMutedAppsNewsIsNotTold() {
        val news = line("s", "away", route = "#/app/feed")
        assertEquals(emptyList<String>(), told(listOf(news), muted = listOf("feed")))
        assertEquals(listOf("s"), told(listOf(news), muted = listOf("other")))
    }

    @Test
    fun aSessionAtWorkIsNotHeardYetSoItsEndIsNews() {
        assertEquals(setOf("ask"), heardKeys(listOf(line("ask", "waiting"), line("s", "away", state = "working"))))
    }
}
