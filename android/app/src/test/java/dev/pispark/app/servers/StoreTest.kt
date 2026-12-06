package dev.pispark.app.servers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StoreTest {
    @get:Rule val folder = TemporaryFolder()

    private fun file() = File(folder.root, "saved.json")

    @Test
    fun startsEmptyAndLocked() {
        val saved = Store(file()).saved.value
        assertTrue(saved.servers.isEmpty())
        assertTrue(saved.lock)
        assertNull(saved.last)
    }

    @Test
    fun keepsServersAcrossRestarts() {
        val store = Store(file())
        val a = store.add("Hydrogen", "https://hydrogen.ts.net")
        store.add(" ", "https://pi.example.com")
        store.rename(a.id, "  Home  ")
        store.setLast(a.id)
        store.setLock(false)

        val again = Store(file()).saved.value
        assertEquals(listOf("Home", "Pi"), again.servers.map { it.name })
        assertEquals(a.id, again.last)
        assertFalse(again.lock)
    }

    @Test
    fun theSameOriginIsAddedOnce() {
        val store = Store(file())
        val a = store.add("A", "https://pi.example.com")
        assertEquals(a, store.add("B", "https://pi.example.com"))
        assertEquals(1, store.saved.value.servers.size)
    }

    @Test
    fun eachServerTakesAFreeColour() {
        val store = Store(file())
        val colors = (0 until SERVER_COLORS).map { store.add("", "https://s$it.example.com").color }
        assertEquals((0 until SERVER_COLORS).toList(), colors)
        store.remove(
            store.saved.value.servers[2]
                .id,
        )
        assertEquals(2, store.add("", "https://new.example.com").color)
    }

    @Test
    fun removingTheLastOpenServerForgetsIt() {
        val store = Store(file())
        val a = store.add("A", "https://a.example.com")
        store.setLast(a.id)
        store.remove(a.id)
        assertNull(store.saved.value.last)
        assertTrue(
            store.saved.value.servers
                .isEmpty(),
        )
    }

    @Test
    fun aDamagedFileStartsFresh() {
        file().writeText("{ not json")
        assertTrue(
            Store(file())
                .saved.value.servers
                .isEmpty(),
        )
    }

    @Test
    fun anEmptyNameIsNotARename() {
        val store = Store(file())
        val a = store.add("A", "https://a.example.com")
        store.rename(a.id, "   ")
        assertEquals(
            "A",
            store.saved.value.servers
                .single()
                .name,
        )
    }

    @Test
    fun takesTheServersOwnNameUnlessThePersonNamedIt() {
        val store = Store(file())
        // The add dialog fills in a name made from the address; that one is not the person's.
        val plain =
            store.add(
                suggestedName("https://prakash-desktop.tail1a468.ts.net:3400"),
                "https://prakash-desktop.tail1a468.ts.net:3400",
            )
        val named = store.add("Work laptop", "https://laptop.tail1a468.ts.net")
        store.nameFromServer(plain.id, " Hydrogen ")
        store.nameFromServer(named.id, "PRAKASH-LAPTOP")
        assertEquals(
            listOf("Hydrogen", "Work laptop"),
            store.saved.value.servers
                .map { it.name },
        )

        // Renamed here, it keeps the person's name; an empty name from the server changes nothing.
        store.rename(plain.id, "Home")
        store.nameFromServer(plain.id, "Hydrogen")
        store.nameFromServer(plain.id, " ")
        assertEquals(
            "Home",
            Store(file())
                .saved.value.servers
                .first()
                .name,
        )
    }
}
