package dev.pispark.app.servers

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotifyTest {
    @Test
    fun `questions and failures are told by default, finished sessions are not`() {
        val notify = Notify()
        assertTrue(notify.tells("waiting"))
        assertTrue(notify.tells("failed"))
        assertFalse(notify.tells("away"))
        assertFalse(notify.tells("something new"))
    }

    @Test
    fun `each kind follows its own switch`() {
        val notify = Notify(waiting = false, finished = true)
        assertFalse(notify.tells("waiting"))
        assertTrue(notify.tells("away"))
    }
}
