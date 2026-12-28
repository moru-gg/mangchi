package gg.moru.mangchi.ui

import java.util.function.Supplier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class SwapTest {
    private open class Font(val name: String)

    /** One that draws with another, as ours does and as some of mods do. */
    private class Around(name: String, val inner: Font) : Font(name)
    private open class Widget(val font: Font)
    private class Button(font: Font, var second: Font?) : Widget(font)
    private class Screen(val title: Widget, val rows: List<Widget?>, val lambda: Supplier<String>, val none: Widget?)

    private val made = HashMap<Any, Any>()
    private val swap = Swap(Font::class.java) { font -> if ((font as Font).name.endsWith("!")) font else made.getOrPut(font) { Font(font.name + "!") } }

    @Test
    fun `everything that has a font gets the other one, and its own again`() {
        val usual = Font("usual")
        val button = Button(usual, null)
        val row = Widget(Font("row"))
        val screen = Screen(button, listOf(row, null, button), { usual.name }, null)
        swap.inParts(screen, Any::class.java)
        assertEquals(listOf("usual!", "row!", null), listOf(button.font.name, row.font.name, button.second?.name))
        // As the game does it when a screen is laid out while it is drawn.
        button.second = button.font
        assertEquals("usual", screen.lambda.get(), "nobody can change that")

        swap.back()
        assertEquals(listOf("usual", "row", "usual!"), listOf(button.font.name, row.font.name, button.second?.name))
        assertEquals(usual, button.font)

        swap.`in`(button)
        swap.back()
        assertEquals("usual!", button.second?.name, "what somebody took meanwhile is his")
    }

    private class Page(var font: Font, val field: Widget)

    private val ours = Swap(Font::class.java) { font -> if (font is Around && font.name == "ours") font else made.getOrPut(font) { Around("ours", font as Font) } }

    /** A screen has its font in a field, so that is one of its parts as well. It would draw with itself, and never end. */
    @Test
    fun `what stands in for a font keeps the one it draws with`() {
        val usual = Font("usual")
        val ofMod = Around("mod", usual)
        val page = Page(usual, Widget(ofMod))
        repeat(2) {
            ours.`in`(page)
            ours.inParts(page, Any::class.java)
            assertSame(usual, (page.font as Around).inner)
            assertSame(ofMod, (page.field.font as Around).inner)
            assertSame(usual, ofMod.inner, "a mod draws with that by itself")
            ours.back()
            assertSame(usual, page.font)
            assertSame(ofMod, page.field.font)
        }
    }

    @Test
    fun `who gets another font while the screen is drawn keeps that`() {
        val page = Page(Font("usual"), Widget(Font("row")))
        ours.`in`(page)
        val around = Around("mod", page.font)
        page.font = around
        ours.back()
        assertSame(around, page.font)
        ours.`in`(page)
        assertSame(around, (page.font as Around).inner)
        assertEquals("usual", ((around.inner as Around).inner).name)
    }
}
