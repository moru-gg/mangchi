package gg.moru.mangchi.core

import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class FolderTest {
    @TempDir
    lateinit var path: Path

    private val log = Said()

    /** What Windows says to somebody who wants to put another file there. */
    private fun open(): Nothing = throw AccessDeniedException("settings.json")

    @Test
    fun `a file that is open for a moment is replaced after it`() {
        var left = 5
        assertEquals("replaced", patiently { if (left-- > 0) open() else "replaced" })
    }

    @Test
    fun `nobody waits long for one that stays open`() {
        val began = System.nanoTime()
        assertFailsWith<AccessDeniedException> { patiently { open() } }
        assertTrue(System.nanoTime() - began < 2_000_000_000)
    }

    /** Only Windows lets the one be in the way of the other. */
    @Test
    fun `nothing that is written gets lost while others read it`() {
        val folder = Folder(path, log)
        folder.write("settings.json", "0".toByteArray())
        val isOver = AtomicBoolean()
        val reader = thread {
            while (!isOver.get()) {
                folder.read("settings.json")
                Thread.sleep(1)
            }
        }
        try {
            for (i in 1..200) {
                folder.write("settings.json", "$i".toByteArray())
                assertEquals("$i", String(Files.readAllBytes(path.resolve("settings.json"))))
            }
        } finally {
            isOver.set(true)
            reader.join()
        }
        assertEquals(emptyList(), log.lines)
        assertEquals(listOf("settings.json"), Files.newDirectoryStream(path).use { files -> files.map { it.fileName.toString() } })
    }
}
