package gg.moru.mangchi.ui

import gg.moru.mangchi.core.TextKind
import gg.moru.mangchi.core.TextRow
import gg.moru.mangchi.core.TextRows
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.io.TempDir
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TextEditorTest {
    @TempDir
    lateinit var folder: Path

    @Test
    fun `one Enter saves the last composed Korean syllable exactly once`() {
        TranslatorFixture(folder).use { fixture ->
            val words = Words.of("ko_kr")
            val editor = TextEditor(fixture.supply, fixture.translator, words)
            val row = fixture.entries.first()
            editor.choose(row, fixture.result.join())
            editor.field!!.value.selectAll()
            val keys = Keyboard()
            val c = Controls(Painter(Typefaces.load()), Mouse(), keys).apply { m = Measures(854, 480, 2) }
            val canvas = Paper(854, 480, 2f)
            c.painter.begin(canvas)
            "내 설정".codePoints().forEach(keys::type)
            editor.input(c)
            keys.composing = "기"
            var applied = 0
            editor.paint(c, 400f, 60f, 420f, 350f, true, { applied++ }, {})
            assertNull(fixture.edits[row.key])
            keys.composing = ""
            keys.type('기'.code)
            keys.press(Key.ENTER)
            editor.input(c)
            editor.paint(c, 400f, 60f, 420f, 350f, true, { applied++ }, {})
            keys.next()
            editor.paint(c, 400f, 60f, 420f, 350f, true, { applied++ }, {})
            assertEquals(1, applied)
            assertEquals("내 설정기", fixture.edits[row.key]?.text)
            assertNull(fixture.edits.draft)
            c.painter.end()
            c.pictures.close()
        }
    }

    @Test
    fun `Shift Enter puts the committed syllable before the new line`() {
        val keys = Keyboard()
        val field = TextField("내 설정", Words.of("ko_kr"))
        val c = Controls(Painter(Typefaces.load()), Mouse(), keys).apply { m = Measures(854, 480, 2) }
        c.painter.begin(Paper(854, 480, 2f))
        keys.composing = "기"
        keys.composing = ""
        keys.type('기'.code)
        keys.press(Key.ENTER, shift = true)
        field.input(c)
        assertEquals("내 설정기\n", field.value.text())
        c.painter.end()
        c.pictures.close()
    }

    @Test
    fun `entering holds the visible tooltip and Escape can release it before leaving`() {
        TranslatorFixture(folder).use { fixture ->
            val mode = EditMode(Typefaces.load(), fixture.supply, Words.of("ko_kr"), fixture.translator, null, Runnable {}, Runnable {})
            val canvas = Paper(854, 480, 2f)
            canvas.drawn = listOf(Spot(fixture.entries.first().shown, 24f, 160f, 340f, 182f, 1))
            mode.frame(canvas, 20f, 150f)
            assertTrue(canvas.isHeld)
            mode.key(Key.ESCAPE.code, false, false, false)
            mode.frame(canvas, 20f, 150f)
            assertFalse(canvas.isHeld)
            assertFalse(canvas.isClosed)
            mode.pressed(600f, 300f, 0)
            mode.released(600f, 300f, 0)
            mode.frame(canvas, 600f, 300f)
            assertTrue(canvas.isHeld)
            mode.key(Key.ESCAPE.code, false, false, false)
            mode.frame(canvas, 600f, 300f)
            assertFalse(canvas.isHeld)
            mode.key(Key.ESCAPE.code, false, false, false)
            mode.frame(canvas, 600f, 300f)
            mode.frame(canvas, 600f, 300f)
            assertTrue(canvas.isClosed)
            mode.closed()
        }
    }

    /** A mod's thing, the title of its page and three more are called the same. */
    @Test
    fun `what is changed is the text that stands there and none that only says the same`() {
        TranslatorFixture(folder).use { fixture ->
            val keys = listOf("botania.nei.lexica", "botania.entry.lexicon", "item.botania.lexicon", "botania.page.lexicon", "botania.gui.lexicon")
            fixture.result = CompletableFuture.completedFuture(TextRows(keys.map {
                TextRow(it, "botania", TextKind.OTHER, "Lexica Botania", "보타니아 사전", true, null)
            }))
            fixture.asked = listOf("botania.gui.lexicon", "botania.entry.lexicon", "item.botania.lexicon")
            for ((tooltip, key) in listOf(0 to "botania.gui.lexicon", 1 to "item.botania.lexicon")) {
                val mode = EditMode(Typefaces.load(), fixture.supply, Words.of("ko_kr"), fixture.translator, null, Runnable {}, Runnable {})
                val canvas = Paper(854, 480, 2f)
                canvas.drawn = listOf(Spot("보타니아 사전", 24f, 160f, 340f, 182f, tooltip))
                mode.frame(canvas, 40f, 170f)
                mode.pressed(40f, 170f, 0)
                mode.released(40f, 170f, 0)
                mode.frame(canvas, 40f, 170f)
                get<CompletableFuture<*>?>(get<Later<List<TextRow>>>(mode, "matched"), "future")!!.get(2, TimeUnit.SECONDS)
                mode.frame(canvas, 40f, 170f)
                val before = fixture.edits.all.map { it.key }.toSet()
                mode.key(Key.A.code, true, false, false)
                "내 사전".forEach { mode.typed(it.code) }
                mode.key(Key.ENTER.code, false, false, false)
                mode.frame(canvas, 40f, 170f)
                assertEquals(setOf(key), fixture.edits.all.map { it.key }.toSet() - before)
                assertEquals("내 사전", fixture.edits[key]?.text)
                mode.closed()
            }
        }
    }

    @Test
    fun `Escape keeps letters typed in the same frame before closing the card`() {
        TranslatorFixture(folder).use { fixture ->
            val mode = EditMode(Typefaces.load(), fixture.supply, Words.of("ko_kr"), fixture.translator, null, Runnable {}, Runnable {})
            val canvas = Paper(854, 480, 2f)
            canvas.drawn = listOf(Spot(fixture.entries.first().shown, 24f, 160f, 340f, 182f, 1))
            mode.frame(canvas, 40f, 170f)
            mode.pressed(40f, 170f, 0)
            mode.released(40f, 170f, 0)
            mode.frame(canvas, 40f, 170f)
            val pending = get<Later<List<TextRow>>>(mode, "matched")
            get<CompletableFuture<*>?>(pending, "future")!!.get(2, TimeUnit.SECONDS)
            mode.frame(canvas, 40f, 170f)
            assertTrue(canvas.isHeld)
            mode.key(Key.A.code, true, false, false)
            mode.typed('새'.code)
            mode.key(Key.ESCAPE.code, false, false, false)
            mode.frame(canvas, 40f, 170f)
            assertEquals("새", fixture.edits.draft?.text)
            assertNull(fixture.edits[fixture.entries.first().key])
            assertFalse(canvas.isHeld)
            assertFalse(canvas.isClosed)
            mode.key(Key.ESCAPE.code, false, false, false)
            mode.frame(canvas, 40f, 170f)
            mode.frame(canvas, 40f, 170f)
            assertTrue(canvas.isClosed)
            mode.closed()
        }
    }
}
