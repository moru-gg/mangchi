package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Font
import gg.moru.mangchi.core.FontChoice
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.CompletableFuture
import org.junit.jupiter.api.io.TempDir
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FontPageTest {
    @TempDir
    lateinit var folder: Path

    @Test
    fun `weight choices pick the closest installed member of each named group`() {
        val weights = listOf(100, 200, 300, 350, 400, 450, 500, 600, 700, 800, 900)
        assertEquals(listOf(300, 400, 700), FontWeight.values().map { it.of(weights) })
        assertEquals(listOf(null, 450, 600), FontWeight.values().map { it.of(listOf(450, 600)) })
    }

    @Test
    fun `the chosen Korean name is visible among two hundred fonts and the list stays in order`() {
        TranslatorFixture(folder).use { fixture ->
            val fonts = (1..200).map { Font(String.format(Locale.ROOT, "글꼴 %03d", it), listOf(300, 400, 700), true) }
            val chosen = fonts[179].name
            put(fixture.fonts, "chosen", FontChoice(chosen))
            val words = Words.of("ko_kr")
            val page = FontPage(fixture.fonts, words, {}, CompletableFuture.completedFuture(fonts))
            val canvas = draw(page)
            val names = fonts.mapTo(HashSet()) { it.name }
            val shown = canvas.texts.filter { it in names }
            assertTrue(chosen in shown)
            assertTrue(shown.size < 12)
            assertEquals(shown.sorted(), shown)
            assertTrue(listOf("얇게", "보통", "굵게").all { it in canvas.texts })
            assertFalse("400" in canvas.texts)
        }
    }

    @Test
    fun `a font with one weight has no weight row`() {
        TranslatorFixture(folder).use { fixture ->
            put(fixture.fonts, "chosen", FontChoice("한 가지"))
            val words = Words.of("ko_kr")
            val page = FontPage(fixture.fonts, words, {}, CompletableFuture.completedFuture(listOf(Font("한 가지", listOf(400), true))))
            assertFalse(words.fontWeight in draw(page).texts)
        }
    }

    private fun draw(page: FontPage): Paper {
        val c = Controls(Painter(gameFaces()), Mouse(), Keyboard()).apply { m = Measures(854, 480, 2) }
        val canvas = Paper(854, 480, 2f)
        c.painter.begin(canvas)
        page.content(c, 0f, 0f, 822f, 370f)
        c.painter.end()
        c.pictures.close()
        return canvas
    }
}
