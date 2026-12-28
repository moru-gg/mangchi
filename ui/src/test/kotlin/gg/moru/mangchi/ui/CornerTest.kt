package gg.moru.mangchi.ui

import java.util.BitSet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CornerTest {
    private val corner = Corner()

    /** A game whose pixels nobody can read. */
    private val blind = Sight { _, _, _, _ -> null }

    private fun place(across: Int, down: Int, vararg taken: List<Int>, sight: Sight = blind): String {
        corner.begin(Any(), across, down, 76, 0)
        for ((x, y, width, height) in taken) corner.take(x, y, width, height)
        corner.look(sight)
        return place()
    }

    private fun place() = if (corner.isFree) "${corner.x} ${corner.y}${if (corner.isWide) "" else " icon"}" else "none"

    @Test
    fun `the upper right when nothing is there`() {
        assertEquals("559 5", place(640, 360, listOf(220, 138, 200, 20)))
    }

    /** Craft to Exile 2 has its logo there, and a picture behind everything. */
    @Test
    fun `above the copyright when a logo reaches into the upper corners`() {
        assertEquals("559 324", place(640, 360, listOf(0, 0, 640, 360), listOf(50, 0, 533, 110)))
    }

    @Test
    fun `an icon where a word has no room`() {
        val columns = arrayOf(listOf(100, 0, 300, 240), listOf(0, 0, 60, 240))
        assertEquals("402 5 icon", place(427, 240, *columns))
    }

    @Test
    fun `stays where it was, though a better place is free now`() {
        place(640, 360, listOf(560, 0, 80, 40))
        assertEquals("559 324", place(640, 360))
        assertEquals("559 5", place(640, 360, listOf(560, 300, 80, 40)))
    }

    @Test
    fun `nowhere rather than over something`() {
        assertEquals("none", place(427, 240, listOf(0, 0, 60, 240), listOf(60, 0, 300, 240), listOf(360, 0, 67, 240)))
    }

    @Test
    fun `goes with the window at once, and with what moves a little later`() {
        val screen = Any()
        assertTrue(corner.begin(screen, 640, 360, 76, 0))
        assertFalse(corner.begin(screen, 640, 360, 76, 16))
        assertTrue(corner.begin(screen, 427, 240, 76, 32))
        assertTrue(corner.begin(screen, 427, 240, 76, 300))
    }

    class Picture(private val isThere: Boolean, private val x: Int = 560, private val y: Int = 0) {
        fun getAbsoluteX() = x
        fun getAbsoluteY() = y
        fun getAbsoluteWidth() = 80
        fun getAbsoluteHeight() = 40
        fun shouldRender() = isThere
    }

    @Test
    fun `goes out of the way of what another mod draws`() {
        corner.begin(Any(), 640, 360, 76, 0)
        corner.take(Picture(true))
        corner.take("something without a place")
        corner.look(blind)
        assertTrue(corner.isFree)
        assertEquals(324, corner.y)
    }

    /** As the game has them, and as a mod that puts its own in their place. */
    open class Notices(rows: Int) {
        private val used = BitSet().apply { set(0, rows) }
    }

    class Others(rows: Int) : Notices(rows)

    /** As before 1.19. */
    class OldNotices(vararg shown: String?) {
        private val height = intArrayOf(32)
        private val shown = arrayOf(*shown)
    }

    @Test
    fun `not below a notice that stays`() {
        for ((notices, y) in listOf(
            Notices(0) to 5, Notices(1) to 324, Others(2) to 324, OldNotices(null, null) to 5, OldNotices(null, "one") to 324, Any() to 5,
        )) {
            val corner = Corner()
            corner.begin(Any(), 640, 360, 76, 0)
            corner.takeNotices(notices)
            corner.look(blind)
            assertEquals(y, corner.y)
        }
    }

    @Test
    fun `not of what it does not draw`() {
        corner.begin(Any(), 640, 360, 76, 0)
        corner.take(Picture(false))
        corner.look(blind)
        assertEquals(5, corner.y)
    }

    /** A window of 427 x 240 of the game's own pixels, each three of the window's. */
    private class Window(ground: (Int, Int) -> Int) : Sight {
        private val across = 427 * 3
        private val colors = IntArray(across * 240 * 3) { ground(it % across, it / across) }

        fun draw(x: Int, y: Int, width: Int, height: Int, color: Int) = apply {
            for (line in y * 3 until (y + height) * 3) colors.fill(color, line * across + x * 3, line * across + (x + width) * 3)
        }

        /** Letters as a title has them, of strokes, an edge around each. */
        fun write(x: Int, y: Int, count: Int, size: Int, color: Int, edge: Int) = apply {
            for (at in 0 until count) {
                val left = x + at * size
                draw(left, y, size - 2, size, edge)
                draw(left + 1, y + 1, size / 4, size - 2, color)
                draw(left + 1, y + 1, size - 4, size / 5, color)
                draw(left + 1, y + size / 2, size - 5, size / 5, color)
            }
        }

        override fun at(x: Int, y: Int, width: Int, height: Int) = Pixels(width * 3, height * 3, IntArray(width * height * 9) {
            colors[(y * 3 + it / (width * 3)) * across + x * 3 + it % (width * 3)]
        })
    }

    private fun sky() = Window { x, y -> 0x4060C0 + (y / 12 shl 16) + (x / 40 shl 8) }

    /** Leaves and stones near by: every few pixels another color, blurred, as the game stretches its panorama. */
    private fun forest(seed: Int): Window {
        val random = java.util.Random(seed.toLong())
        val shades = IntArray(400 * 300) { 40 + random.nextInt(150) }
        return Window { x, y ->
            val (left, top) = x / 4 to y / 4
            val (right, low) = x % 4 to y % 4
            val upper = shades[top * 400 + left] * (4 - right) + shades[top * 400 + left + 1] * right
            val lower = shades[(top + 1) * 400 + left] * (4 - right) + shades[(top + 1) * 400 + left + 1] * right
            val shade = (upper * (4 - low) + lower * low) / 16
            (shade / 2 shl 16) + (shade shl 8) + shade / 3
        }
    }

    @Test
    fun `a sky, stars and a forest are only a background`() {
        val random = java.util.Random(7)
        val night = Window { _, _ -> if (random.nextInt(60) == 0) 0xFFFFFF else 0x201040 }
        for (ground in listOf(sky(), night, forest(1), forest(2))) assertEquals("346 5", Corner().run {
            begin(Any(), 427, 240, 76, 0)
            look(ground)
            "$x $y"
        })
    }

    /** Roguelike Adventures and Dungeons 2: one picture up to there, and another one in the lower right. */
    @Test
    fun `goes out of the way of a title that is a picture`() {
        val title = { ground: Window -> ground.write(4, 10, 16, 25, 0xFFFFFF, 0x101010) }
        assertEquals("346 204", place(427, 240, sight = title(sky())))
        assertEquals("346 204", place(427, 240, sight = title(forest(3))))
        assertEquals("5 204", place(427, 240, sight = title(sky()).write(360, 215, 3, 18, 0xFFFFFF, 0x101010)))
    }

    @Test
    fun `goes out of the way of a small logo and of small print`() {
        assertEquals("346 204", place(427, 240, sight = sky().write(400, 6, 1, 14, 0xE04020, 0x301010)))
        assertEquals("5 5", place(427, 240, listOf(340, 190, 87, 50), sight = forest(4).write(300, 6, 12, 7, 0x909090, 0x303030)))
    }

    /** Create: Astral has a credit in the upper right, buttons on the left, and a text in the lower right that is often empty. */
    @Test
    fun `a text nobody sees is better to cover than one that is there`() {
        fun place(screen: Window): String {
            corner.begin(Any(), 427, 240, 76, 0)
            corner.take(0, 0, 90, 30)
            corner.take(0, 200, 90, 40)
            corner.take(Picture(true, 340, 200))
            corner.look(screen)
            return place()
        }
        assertEquals("346 204", place(sky().write(300, 4, 8, 15, 0x7030A0, 0x201030)))
        assertEquals("346 5", place(sky().write(400, 8, 3, 7, 0x7030A0, 0x201030).write(300, 204, 6, 18, 0xFFFFFF, 0)))
    }

    @Test
    fun `where there is least when something is everywhere`() {
        val full = sky().write(0, 5, 17, 25, 0xFFFFFF, 0).write(0, 200, 17, 25, 0xFFFFFF, 0).draw(5, 200, 90, 27, 0x4060C0).write(20, 205, 2, 12, 0xFFFFFF, 0)
        assertEquals("5 204", place(427, 240, sight = full))
    }

    @Test
    fun `the first title fades in, and only the first`() {
        fun looks(screen: Any, isTitle: Boolean, from: Long): List<Long> = (0L..7_000L step 50).filter {
            corner.begin(screen, 640, 360, 76, from + it)
            corner.looks(from + it, isTitle, false).also { looks -> if (looks) corner.look(blind) }
        }
        assertEquals(listOf(2_200L, 5_000L), looks("title", true, 0))
        assertEquals(listOf(100L, 1_000L, 5_000L), looks(7, false, 10_000))
        assertEquals(listOf(100L, 1_000L, 5_000L), looks("title again", true, 20_000))
    }

    @Test
    fun `not there until somebody has looked, and at once the next time`() {
        corner.begin("title", 427, 240, 76, 0)
        corner.find()
        assertEquals("none", place())
        corner.look(sky().write(4, 10, 16, 25, 0xFFFFFF, 0))
        assertEquals("346 204", place())
        corner.begin(7, 427, 240, 76, 500)
        corner.look(blind)
        assertEquals("346 204", place(), "the same corner on every screen")

        corner.begin("title, another one", 427, 240, 76, 1_000)
        corner.find()
        assertEquals("346 204", place())
    }

    /** From 26.1 on the game gives a picture some frames later, and the button is in the next one. */
    @Test
    fun `looks once where the button would be in the picture, and does not wait forever for one`() {
        corner.begin(7, 640, 360, 76, 0)
        assertTrue(corner.looks(100, false, true))
        corner.look(blind)
        assertFalse(corner.looks(1_000, false, true))

        corner.begin("", 640, 360, 76, 10_000)
        for (time in longArrayOf(10_100, 11_000, 15_000)) assertTrue(corner.looks(time, false, true))
        assertFalse(corner.looks(15_500, false, true))
        corner.find()
        assertEquals("none", place())
        corner.looks(16_100, false, true)
        assertEquals("559 5", place())
    }

    @Test
    fun `is there when the pixels cannot be read`() {
        assertEquals("346 5", place(427, 240, sight = { _, _, _, _ -> throw IllegalStateException("no graphics card") }))
    }
}
