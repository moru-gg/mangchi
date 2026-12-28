package gg.moru.mangchi.core

import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class ChecksTest {
    @TempDir
    lateinit var folder: Path

    private val server = TestSite()
    private val said = CopyOnWriteArrayList<String>()
    private val heads = CopyOnWriteArrayList<String?>()
    private val modpack = Credit("6b117fe1", "Craft to Exile 2", "누구", "model")
    private val mod = Credit("0c1", "Create", null, "hand")
    private val file get() = folder.resolve("checks.json").toFile()

    @AfterTest
    fun close() {
        Thread.getAllStackTraces().keys.filter { it.name == "${About.ID} checks" }.forEach { it.interrupt() }
        server.close()
    }

    private fun checks() = Checks(Game(Loader.FORGE, "1.20.1", folder, Said()), Folder(folder, Said()), server.address + "checks")

    private fun answer(status: Int, retry: String? = null) {
        server.answer = { exchange, _ ->
            said += String(exchange.requestBody.readBytes(), Charsets.UTF_8)
            heads += exchange.requestHeaders.getFirst("X-Moru-Client")
            retry?.let { exchange.responseHeaders.add("Retry-After", it) }
            exchange.sendResponseHeaders(status, -1)
        }
    }

    private fun until(what: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!what()) if (System.nanoTime() < end) Thread.sleep(10) else error("it never came")
    }

    @Test
    fun `what is shown is what is sent, to the letter`() {
        answer(200)
        val checks = checks()
        val shown = checks.text(modpack, setOf(Fault.LETTERS, Fault.UNCHANGED), Instant.parse("2026-12-26T03:12:00.7Z"))
        assertEquals(
            """
            {
              "checks": [{
                "translation": "6b117fe1",
                "works": false,
                "why": ["unchanged", "letters"],
                "minecraft": "1.20.1",
                "loader": "forge",
                "client": "${About.VERSION}",
                "at": "2026-12-26T03:12:00Z"
              }]
            }
            """.trimIndent(),
            shown,
        )
        checks.send(shown)
        until { checks.state == Checks.State.SENT }
        assertEquals(listOf(shown), said)
        assertEquals("moru-mod/${About.VERSION}", heads.single())
        assertFalse(file.exists())
    }

    @Test
    fun `without a network it waits, and the next game sends it`() {
        answer(503)
        val first = checks()
        val early = first.text(modpack, emptySet(), Instant.parse("2026-12-26T03:00:00Z"))
        first.send(early)
        until { first.state == Checks.State.WAITING }
        assertFalse("why" in early)
        first.send(first.text(mod, setOf(Fault.MEANING)))
        until { said.size == 2 }
        val late = first.text(modpack, setOf(Fault.CRASH))
        first.send(late)
        until { said.size == 3 }
        assertTrue(file.exists())
        said.clear()

        answer(200)
        val next = checks()
        next.deliver()
        until { !file.exists() }
        assertEquals(2, said.size, "of two about one translation only the later one goes")
        assertEquals(late, said.last())
    }

    @Test
    fun `what the site does not understand is not said again`() {
        answer(400)
        val checks = checks()
        checks.send(checks.text(mod, emptySet()))
        until { checks.state == Checks.State.REFUSED }
        assertFalse(file.exists())
        assertEquals(1, said.size)
    }

    @Test
    fun `a site that has too much to do is asked again when it says so`() {
        answer(429, retry = "1")
        val checks = checks()
        checks.send(checks.text(mod, emptySet()))
        until { said.size == 1 }
        answer(200)
        until { checks.state == Checks.State.SENT }
        assertEquals(said[0], said[1])
    }
}
