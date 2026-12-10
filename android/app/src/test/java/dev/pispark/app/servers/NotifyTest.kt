package dev.pispark.app.servers

import dev.pispark.app.web.LineKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotifyTest {
    @Test
    fun `questions and failures are told by default, finished sessions are not`() {
        val notify = Notify()
        assertTrue(notify.tells(LineKind.Waiting))
        assertTrue(notify.tells(LineKind.Failed))
        assertFalse(notify.tells(LineKind.Away))
        assertFalse(notify.tells(LineKind.Other))
    }

    @Test
    fun `each kind follows its own switch`() {
        val notify = Notify(waiting = false, finished = true)
        assertFalse(notify.tells(LineKind.Waiting))
        assertTrue(notify.tells(LineKind.Away))
    }
}
