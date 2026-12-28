package gg.moru.mangchi.ui

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.io.TempDir
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TranslatorActionsTest {
    @TempDir
    lateinit var folder: Path

    private class Screen(val page: Page) : java.io.Closeable {
        val mouse = Mouse()
        val c = Controls(Painter(Typefaces.load()), mouse, Keyboard()).apply { m = Measures(854, 480, 2) }
        private val canvas = Paper(854, 480, 2f)
        fun frame() {
            canvas.clear()
            c.painter.begin(canvas)
            page.input(c)
            page.content(c, 0f, 0f, 822f, 370f)
            c.painter.end()
            mouse.next()
            c.keys.next()
        }
        fun settle() {
            repeat(3) {
                frame()
                for (field in page.javaClass.declaredFields) {
                    field.isAccessible = true
                    val later = field.get(page) as? Later<*> ?: continue
                    if (field.name == "login") continue
                    get<CompletableFuture<*>?>(later, "future")?.get(2, TimeUnit.SECONDS)
                }
            }
        }
        fun click(x: Float, y: Float) { mouse.press(x, y); mouse.release(); frame() }
        override fun close() { page.closed(); c.pictures.close() }
    }

    @Test
    fun `a file is only a preview until loaded and loading first keeps the current edits`() {
        TranslatorFixture(folder).use { fixture ->
            val row = fixture.entries.first()
            fixture.edits.put(listOf(row), "첫 번역")
            val files = Files.createDirectories(fixture.folder.resolve("mangchi/edits/files"))
            fixture.edits.write(files.resolve("from-a-file.json"), "Workshop")
            fixture.edits.put(listOf(row), "지금 번역")
            val words = Words.of("ko_kr")
            Screen(Saves(fixture.supply, fixture.translator, fixture.folder, "Workshop", words, { true }) {}).use { screen ->
                screen.settle()
                val exportWidth = screen.c.buttonWidth(words.exportFile, null, 3f)
                screen.click(14f + exportWidth + 20f, 307f)
                screen.settle()
                screen.click(80f, 80f)
                screen.settle()
                assertEquals("지금 번역", fixture.edits[row.key]?.text)
                screen.click(410f, 260f)
                screen.settle()
                assertEquals("첫 번역", fixture.edits[row.key]?.text)
                assertTrue(fixture.edits.saves.any { save -> save.edits.any { it.key == row.key && it.text == "지금 번역" } })
            }
        }
    }

    @Test
    fun `search results do not move typing into a translation before Enter`() {
        TranslatorFixture(folder).use { fixture ->
            val page = TextList(fixture.supply, fixture.translator, Words.of("ko_kr"), { true }, {}, {}, {})
            Screen(page).use { screen ->
                screen.frame()
                put(page, "changedAt", 0L)
                screen.settle()
                for (letter in "Furnace") {
                    screen.c.keys.type(letter.code)
                    screen.frame()
                    put(page, "changedAt", 0L)
                    screen.settle()
                }
                assertTrue(fixture.edits.draft == null)
                screen.c.keys.press(Key.ENTER)
                screen.frame()
                screen.c.keys.type('!'.code)
                screen.frame()
                assertEquals(fixture.entries.first().key, fixture.edits.draft?.key)
                assertTrue(fixture.edits.draft!!.text.endsWith("!"))
            }
        }
    }
}
