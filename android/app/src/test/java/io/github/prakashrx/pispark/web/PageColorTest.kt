package io.github.prakashrx.pispark.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageColorTest {
    @Test
    fun readsOpaqueColours() {
        assertEquals(0xFF212121.toInt(), parsePageColor("\"rgb(33, 33, 33)\""))
        assertEquals(0xFFFFFFFF.toInt(), parsePageColor("\"rgba(255, 255, 255, 1)\""))
    }

    @Test
    fun ignoresAnythingElse() {
        listOf(null, "null", "\"rgba(0, 0, 0, 0)\"", "\"rgba(1, 2, 3, 0.5)\"", "\"red\"", "\"rgb(300, 0, 0)\"", "rgb(1, 2, 3)")
            .forEach { assertNull(it, parsePageColor(it)) }
    }
}
