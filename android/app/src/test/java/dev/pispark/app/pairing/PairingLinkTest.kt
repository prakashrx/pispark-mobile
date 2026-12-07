package dev.pispark.app.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PairingLinkTest {
    private fun parse(
        text: String,
        loopbackHttp: Boolean = false,
    ) = parsePairingLink(text, loopbackHttp)

    @Test
    fun readsPiSparksPairingCode() {
        assertEquals(
            PairingLink("https://hydrogen.tail1a4.ts.net", "123456", "Hydrogen"),
            parse("https://hydrogen.tail1a4.ts.net/pair#code=123456&name=Hydrogen"),
        )
    }

    @Test
    fun theNameIsDecodedAndOptional() {
        assertEquals("Prakash's Desktop", parse("https://pi.example.com/pair#code=000111&name=Prakash%27s+Desktop")?.name)
        assertEquals(PairingLink("https://pi.example.com", "000111", null), parse("https://pi.example.com/pair#code=000111"))
    }

    @Test
    fun aCodeFromBeforeCarriesTheCodeAlone() {
        assertEquals(PairingLink("https://pi.example.com", "654321", null), parse("https://pi.example.com/pair#654321"))
    }

    @Test
    fun anythingElseIsNotAPairingCode() {
        listOf(
            "https://pi.example.com/",
            "https://pi.example.com/pair",
            "https://pi.example.com/pair#code=12345",
            "https://pi.example.com/pair#code=abcdef",
            "https://pi.example.com/settings#code=123456",
            "http://pi.example.com/pair#code=123456",
            "WIFI:S:home;T:WPA;P:secret;;",
            "hello",
        ).forEach { assertNull(it, parse(it)) }
    }

    @Test
    fun loopbackOnlyInDebug() {
        assertNull(parse("http://127.0.0.1:5200/pair#code=123456"))
        assertEquals("http://127.0.0.1:5200", parse("http://127.0.0.1:5200/pair#code=123456", loopbackHttp = true)?.origin)
    }
}
