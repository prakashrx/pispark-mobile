package io.github.prakashrx.pispark.web

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationTest {
    private val origin = "https://hydrogen.ts.net"

    @Test
    fun theServersOwnPagesStay() {
        assertEquals(Navigation.InApp, navigationFor("https://hydrogen.ts.net/#/settings", origin))
        assertEquals(Navigation.InApp, navigationFor("https://HYDROGEN.ts.net:443/api/x", origin))
    }

    @Test
    fun otherPagesOpenOutside() {
        assertEquals(Navigation.Outside, navigationFor("https://github.com/prakashrx/pispark", origin))
        assertEquals(Navigation.Outside, navigationFor("https://hydrogen.ts.net:5176/", origin))
        assertEquals(Navigation.Outside, navigationFor("http://hydrogen.ts.net/", origin))
        assertEquals(Navigation.Outside, navigationFor("mailto:me@example.com", origin))
    }

    @Test
    fun everythingElseIsBlocked() {
        listOf("intent://x#Intent;end", "file:///sdcard/x", "javascript:alert(1)", "content://x", "not a url")
            .forEach { assertEquals(it, Navigation.Blocked, navigationFor(it, origin)) }
    }
}
