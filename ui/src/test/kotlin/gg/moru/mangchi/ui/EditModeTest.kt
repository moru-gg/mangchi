package gg.moru.mangchi.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame

class EditModeTest {
    @Test
    fun `Tab follows reading order wraps and Shift Tab reverses it`() {
        val lower = Spot("lower", 20f, 40f, 60f, 50f, 0)
        val right = Spot("right", 70f, 10f, 90f, 20f, 0)
        val left = Spot("left", 10f, 10f, 40f, 20f, 0)
        val order = ScreenOrder()
        order.update(listOf(lower, right, left))
        assertSame(left, order.next(null, false))
        assertSame(right, order.next(left, false))
        assertSame(lower, order.next(right, false))
        assertSame(left, order.next(lower, false))
        assertSame(lower, order.next(left, true))
        assertSame(right, order.next(lower, true))
        assertSame(lower, order.next(null, true))
    }

    @Test
    fun `a new frame keeps the selected place in the Tab order`() {
        val order = ScreenOrder()
        val old = Spot("old", 10f, 20f, 50f, 30f, 0)
        order.update(listOf(old, Spot("next", 80f, 20f, 100f, 30f, 0)))
        order.update(listOf(Spot("old", 10f, 20f, 50f, 30f, 0), Spot("next", 80f, 20f, 100f, 30f, 0)))
        assertEquals("next", order.next(old, false)?.text)
    }

    @Test
    fun `a wide line leaves room for a short scrollable card below it`() {
        val m = Measures(854, 480, 2)
        val spot = Spot("wide title", 10f, 190f, 844f, 210f, 0)
        val card = CardPlace.beside(m, spot)
        assertFalse(card.y < spot.bottom && card.y + card.height > spot.top)
        assertFalse(card.y + card.height > 480)
    }

    @Test
    fun `an oversized tooltip gets a docked card without covering the clicked line`() {
        val m = Measures(854, 480, 2)
        val tooltip = Spot("tooltip", 10f, 80f, 844f, 400f, 1)
        for (top in listOf(120f, 340f)) {
            val clicked = Spot("clicked", 20f, top, 834f, top + 20f, 1)
            val card = CardPlace.beside(m, tooltip, clicked)
            assertFalse(card.y < clicked.bottom && card.y + card.height > clicked.top)
            assertFalse(card.x < 0 || card.x + card.width > 854 || card.y < 0 || card.y + card.height > 480)
        }
        val paragraph = Spot("paragraph", 0f, 0f, 854f, 480f, 0)
        val card = CardPlace.beside(m, paragraph)
        assertFalse(card.y <= paragraph.top)
        assertFalse(card.y + card.height > 480)
    }

    @Test
    fun `a card beside a tooltip is inside the window and never on its text`() {
        for ((width, height, scale) in listOf(Triple(1920, 1080, 3), Triple(854, 480, 2), Triple(1920, 1080, 4))) {
            val m = Measures(width, height, scale)
            for (left in listOf(m.px(8), width - m.px(158))) {
                val spot = Spot("tooltip", left, m.px(70), left + m.px(150), m.px(110), 1)
                val card = CardPlace.beside(m, spot)
                assertFalse(card.x < 0 || card.y < 0 || card.x + card.width > width || card.y + card.height > height)
                assertFalse(card.x < spot.right && card.x + card.width > spot.left && card.y < spot.bottom && card.y + card.height > spot.top)
            }
        }
    }
}
