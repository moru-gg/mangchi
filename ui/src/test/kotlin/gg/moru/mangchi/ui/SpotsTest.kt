package gg.moru.mangchi.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class SpotsTest {
    private val spots = Spots { if (it == "Chest") "상자" else it }.apply { begin(200, 100) }

    private fun add(text: String, left: Float, top: Float, cut: FloatArray? = null) = spots.add(text, left, top, left + 40, top + 16, cut, spots.tooltip())
    private fun said() = spots.end().map { it.text }

    @Test
    fun `a string is as the player sees it`() {
        assertEquals("상자", spots.seen("Chest"))
        assertEquals("빨강 단추", spots.seen("§c빨강§r 단추§"), "a mark at the end is no color of anything")
    }

    @Test
    fun `a shadow and an edge are the same line`() {
        add("상자", 11f, 11f)
        add("상자", 10f, 10f)
        for ((x, y) in listOf(49 to 50, 51 to 50, 50 to 49, 50 to 51, 50 to 50)) {
            add("위", x.toFloat(), y.toFloat())
            add("아래", x.toFloat(), y + 20f)
        }
        val all = spots.end()
        assertEquals(listOf("상자", "위", "아래"), all.map { it.text })
        assertEquals(10f, all[0].left, "the letters, which come last")
    }

    @Test
    fun `the same word in two places is two lines`() {
        add("철", 10f, 10f)
        add("철", 10f, 30f)
        add("철", 60f, 10f)
        assertEquals(3, said().size)
    }

    @Test
    fun `what is cut off is not there`() {
        val list = floatArrayOf(0f, 20f, 200f, 60f)
        add("above", 10f, 2f, list)
        add("half", 10f, 12f, list)
        add("inside", 10f, 30f, list)
        add("below", 10f, 60f, list)
        add("outside", 210f, 10f)
        add("  ", 10f, 80f)
        val all = spots.end()
        assertEquals(listOf("half", "inside"), all.map { it.text })
        assertEquals(20f to 28f, all[0].top to all[0].bottom)
    }

    @Test
    fun `each tooltip has a number of its own`() {
        add("상자", 10f, 10f)
        spots.tip(true)
        spots.tip(true)
        add("검", 10f, 30f)
        spots.tip(false)
        add("피해", 10f, 50f)
        spots.tip(false)
        add("인벤토리", 10f, 70f)
        spots.tip(true)
        add("방패", 100f, 30f)
        spots.tip(false)
        assertEquals(listOf(0, 1, 1, 0, 2), spots.end().map { it.tooltip })
    }

    @Test
    fun `a tooltip that broke off does not go on in the next frame`() {
        spots.tip(true)
        spots.end()
        spots.begin(200, 100)
        add("상자", 10f, 10f)
        assertEquals(0, spots.end().single().tooltip)
    }

    /** Of a screen that doesn't say when it begins this is all there is to know, and its first line has to be among the others. */
    @Test
    fun `the first line of a frame begins it`() {
        var begun = 0
        spots.begin(200, 100) { begun++ }
        assertEquals(0, begun)
        add("농축기", 10f, 10f)
        add("보관함", 10f, 50f)
        assertEquals(1, begun)
        assertEquals(listOf("농축기", "보관함"), spots.end().map { it.text })
    }
}
