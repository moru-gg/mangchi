package gg.moru.mangchi.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VisibleTextTest {
    @Test
    fun `a list of two hundred thousand rows draws only the visible end`() {
        val canvas = Paper(854, 480, 2f)
        val c = Controls(Painter(Typefaces.load()), Mouse(), Keyboard()).apply { m = Measures(854, 480, 2) }
        c.painter.begin(canvas)
        val scroll = Scroll().apply { at = 200_000 * 40f }
        val drawn = ArrayList<Int>()
        c.list(0f, 0f, 300f, 240f, scroll, 200_000, 40f) { index, _ -> drawn += index }
        assertEquals((199_994 until 200_000).toList(), drawn)
        c.painter.end()
        c.pictures.close()
    }

    @Test
    fun `long original lines fit without measuring their hidden tail and wrapping preserves emoji`() {
        val canvas = Paper(854, 480, 2f)
        val painter = Painter(Typefaces.load())
        painter.begin(canvas)
        val style = Style(16f, 21f)
        val prefix = painter.fit("A long original text ".repeat(2_000), 150f, style)
        assertTrue(prefix.endsWith("…"))
        assertTrue(painter.width(prefix, style) <= 150f)
        val lines = painter.wrap("🌱🛠🌱\n나무", 15f, style)
        assertEquals("🌱🛠🌱나무", lines.joinToString(""))
        assertFalse(lines.any { it.isNotEmpty() && Character.isLowSurrogate(it.first()) })
        assertFalse(lines.any { it.isNotEmpty() && Character.isHighSurrogate(it.last()) })
        painter.end()
    }
}
