package dev.pispark.app.widget

import dev.pispark.app.servers.Server
import dev.pispark.app.servers.ServerState
import dev.pispark.app.web.NowLine
import dev.pispark.app.web.NowState
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetTest {
    private val pc = Server("pc", "PC", "https://pc.example", 0)
    private val hy = Server("hy", "Hydrogen", "https://hy.example", 1)

    private fun asks(vararg keys: String) =
        ServerState.Known(NowState(items = keys.map { NowLine(it, "waiting", it, "", route = "#/s/$it") }))

    @Test
    fun whatNeedsThePersonFollowsEachServersNowAndClearsWhenAnswered() {
        val one = widgetAfter(WidgetData(), pc, asks("a"))
        assertEquals(listOf("a"), one.all.map { it.title })
        val both = widgetAfter(one, hy, asks("b"))
        assertEquals(listOf("a", "b"), both.all.map { it.title })
        // Answered on any device: the server's Now no longer has it, and the widget follows.
        assertEquals(listOf("b"), widgetAfter(both, pc, asks()).all.map { it.title })
    }

    @Test
    fun aServerOutOfReachKeepsItsLinesMarkedUntilHeardAgain() {
        val heard = widgetAfter(WidgetData(), pc, asks("a"))
        val away = widgetAfter(heard, pc, ServerState.Unreachable)
        assertEquals(setOf("pc"), away.away)
        assertEquals(listOf("a"), away.all.map { it.title })
        assertEquals(setOf("pc"), widgetAfter(heard, pc, ServerState.SignedOut).away)
        assertEquals(emptySet<String>(), widgetAfter(away, pc, asks()).away)
    }

    @Test
    fun aServerRemovedLeavesTheWidget() {
        val both = widgetAfter(widgetAfter(WidgetData(), pc, asks("a")), hy, ServerState.Unreachable)
        assertEquals(WidgetData(), widgetKeeping(both, listOf()))
        assertEquals(both, widgetKeeping(both, listOf(pc, hy)))
    }
}
