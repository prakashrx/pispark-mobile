package dev.pispark.app.servers

import dev.pispark.app.web.NowLine
import dev.pispark.app.web.NowState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerWatchTest {
    @Test
    fun aStreamThatEndsKeepsWhatWasKnownAndOneThatFailsSaysSo() {
        assertNull(stateAfter(Followed.Ended))
        assertEquals(ServerState.Unreachable, stateAfter(Followed.Failed))
        assertEquals(ServerState.SignedOut, stateAfter(Followed.SignedOut))
    }

    @Test
    fun reconnectingWaitsLongerEachTimeToAMinuteAndBarelyAfterAStreamEnded() {
        var wait = 0L
        val waits =
            List(7) {
                wait = retryAfter(Followed.Failed, wait)
                wait
            }
        assertEquals(listOf(2_000L, 4_000L, 8_000L, 16_000L, 32_000L, 60_000L, 60_000L), waits)
        assertEquals(RETRY_FIRST_MS, retryAfter(Followed.Ended, 60_000L))
    }

    @Test
    fun aPagesNowKeepsWhatTheServerRunsAndItsApps() {
        val app = HostApp("feed", "Feed", "#/app/feed")
        val now = NowState(waiting = 1, items = listOf(NowLine("s1", "waiting", "Asks", "")))
        assertEquals(
            ServerState.Known(now, "0.10.2", null, listOf(app)),
            ServerState.Known(NowState(), "0.10.2", null, listOf(app)).withNow(now),
        )
        assertEquals(ServerState.Known(now), ServerState.Unreachable.withNow(now))
        assertEquals(ServerState.Known(now), null.withNow(now))
    }

    @Test
    fun onlyNoAnswerAndServerErrorsMeanThePageIsMissing() {
        assertEquals(
            listOf(false, false, true, true, true),
            listOf(200, 304, 404, 502, 503).map {
                dev.pispark.app.web
                    .pageMissing(it)
            },
        )
        assertEquals(listOf(true, true, false), listOf(401, 403, 404).map { signedOut(it) })
    }
}
