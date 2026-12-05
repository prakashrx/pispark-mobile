package io.github.prakashrx.pispark.servers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AddressTest {
    private fun parse(
        input: String,
        loopbackHttp: Boolean = false,
    ) = parseAddress(input, loopbackHttp)

    @Test
    fun aBareHostIsHttps() {
        assertEquals(Address("https://hydrogen.tail1a4.ts.net", "https://hydrogen.tail1a4.ts.net/"), parse(" hydrogen.tail1a4.ts.net "))
    }

    @Test
    fun theOriginIsLowerCaseWithoutDefaultPortOrPath() {
        assertEquals("https://pi.example.com", parse("HTTPS://Pi.Example.com:443/settings?x=1")?.origin)
        assertEquals("https://pi.example.com:8443", parse("https://pi.example.com:8443")?.origin)
    }

    @Test
    fun aPairingLinkOpensPairingFirst() {
        assertEquals("https://pi.example.com/pair#ABC123", parse("https://pi.example.com/pair#ABC123")?.start)
        assertEquals("https://pi.example.com/", parse("https://pi.example.com/pair")?.start)
    }

    @Test
    fun plainHttpOnlyForLoopbackInDebug() {
        assertNull(parse("http://pi.example.com"))
        assertNull(parse("http://127.0.0.1:5200"))
        assertEquals("http://127.0.0.1:5200", parse("http://127.0.0.1:5200", loopbackHttp = true)?.origin)
        assertNull(parse("http://pi.example.com", loopbackHttp = true))
    }

    @Test
    fun anythingElseIsRefused() {
        listOf(
            "",
            "   ",
            "ftp://pi.example.com",
            "file:///sdcard/x",
            "javascript:alert(1)",
            "https://user:pw@pi.example.com",
            "not a host",
            "https://",
        ).forEach { assertNull(it, parse(it)) }
    }

    @Test
    fun theSuggestedNameIsTheFirstPartOfTheHost() {
        assertEquals("Hydrogen", suggestedName("https://hydrogen.tail1a4.ts.net"))
        assertEquals("127.0.0.1", suggestedName("http://127.0.0.1:5200"))
        assertEquals("Localhost", suggestedName("http://localhost:5200"))
    }
}
