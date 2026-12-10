package dev.pispark.app.servers

import dev.pispark.app.web.AnswerKind
import dev.pispark.app.web.LineKind
import dev.pispark.app.web.answerKind
import dev.pispark.app.web.busy
import dev.pispark.app.web.lineKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * PiSpark's `GET /api/now` (its `ServerNow`, in `contract/host-bridge.ts`), as a server of 2026-12 answers it:
 * every field the app reads comes through, and what it doesn't know yet is left alone.
 */
class ContractTest {
    private val answer = javaClass.getResource("/server-now.json")!!.readText()

    @Test
    fun aServersNowReadsWhole() {
        val now = checkNotNull(parseServerNow(answer))
        assertEquals("oxygen", now.name)
        assertEquals("0.10.3", now.update)
        assertEquals(listOf(LineKind.Waiting, LineKind.Failed, LineKind.Away), now.items.map { it.lineKind })
        assertEquals(AnswerKind.Typed, now.items[0].answer?.answerKind)
        assertEquals("Writer", now.items[2].source)
        assertEquals(listOf(true), now.working.map { it.busy })
        assertEquals(listOf("feed"), now.apps.map { it.id })
        assertEquals(listOf("feed"), now.known().muted)
    }

    @Test
    fun anotherVersionOrTooMuchIsNotRead() {
        assertNull(parseServerNow(answer.replace("\"v\":1", "\"v\":2")))
        assertNull(parseServerNow(answer + " ".repeat(64 * 1024)))
    }
}
