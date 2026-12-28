package gg.moru.mangchi.core

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** Whether somebody can change texts at all, and in which language. */
class TranslatorTest {
    @TempDir
    lateinit var folder: Path

    private val log = Said()
    private val texts = object : GameTexts {
        override fun rows() = CompletableFuture<TextRows>()
        override fun asked(isInTooltip: Boolean) = CompletableFuture<List<String>>()
    }

    /** Nobody answers there. */
    private fun supply(version: String = "1.20.1") = Supply(Game(Loader.FORGE, version, folder, log), "http://127.0.0.1:1/", 100)

    @AfterTest
    fun close() {
        val workers = Thread.getAllStackTraces().keys.filter { it.name == About.ID }
        workers.forEach { it.interrupt() }
        workers.forEach { it.join(10_000) }
    }

    private fun until(isSo: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!isSo()) {
            assertTrue(System.nanoTime() < end, "it never came")
            Thread.sleep(2)
        }
    }

    @Test
    fun `nothing of it is there before somebody turns it on`() {
        val supply = supply()
        supply.remember("ko_kr")
        assertFalse(supply.canEdit, "nobody knows yet what this game says")
        supply.texts = texts
        assertTrue(supply.canEdit)
        var changes = 0
        supply.whenEdited { changes++ }
        supply.turn(Switch.NOTICES, false)
        supply.remember("ja_jp")
        assertNull(supply.translator)
        assertFalse(Files.exists(folder.resolve("${About.ID}/edits")))
        assertEquals(0, changes)
    }

    @Test
    fun `each language has its own, and English none`() {
        val supply = supply()
        supply.turn(Switch.TRANSLATOR, true)
        supply.texts = texts
        supply.remember("ko_kr")
        until { supply.translator != null }
        supply.translator!!.edits.put(listOf(Edit("item.create.cog", "create", "Cog", "톱니", "톱니바퀴", 1)))

        supply.remember("en_us")
        assertFalse(supply.canEdit)
        assertNull(supply.translator)
        supply.remember("ja_jp")
        until { supply.translator != null }
        assertEquals("ja_jp" to emptyList(), supply.translator!!.edits.run { language to all })
        until { Files.exists(folder.resolve("${About.ID}/edits/ko_kr.json")) }
        supply.remember("ko_kr")
        until { supply.translator != null }
        assertEquals(listOf("톱니바퀴"), supply.translator!!.edits.all.map { it.text })

        supply.turn(Switch.TRANSLATOR, false)
        assertNull(supply.translator)
        assertTrue(supply.canEdit)
        supply.turn(Switch.TRANSLATOR, true)
        assertEquals(1, supply.translator!!.edits.all.size)
    }
}
