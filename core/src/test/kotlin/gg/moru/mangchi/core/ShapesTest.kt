package gg.moru.mangchi.core

import java.nio.file.Path
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** Fonts whose glyphs are not simply there: those that draw them with small programs, and those that have all weights in one file. */
class ShapesTest {
    @TempDir
    lateinit var folder: Path

    private val log = Said()

    @AfterTest
    fun close() = Thread.getAllStackTraces().keys.filter { it.name == "${About.ID} fonts" }.forEach { it.join(10_000) }

    private fun read(font: TestFont, weight: Int = 400): ReadFont {
        folder.put("fonts/test.otf", font.bytes())
        val fonts = Fonts(Settings(Folder(folder.resolve("mangchi"), log)), log, listOf(folder.resolve("fonts"))) { "en_us" }
        fonts.use(FontChoice("Test", weight))
        return ReadFont(fonts.load(2, FontReader.FREETYPE)!!.file)
    }

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    /** Pieces with a list of where each begins in front of them. */
    private fun index(vararg pieces: ByteArray) = table {
        shorts(pieces.size)
        if (pieces.isNotEmpty()) writeByte(2)
        var at = 1
        if (pieces.isNotEmpty()) shorts(at)
        for (piece in pieces) shorts((at + piece.size).also { at = it })
        pieces.forEach(::write)
    }

    /** Numbers and what is done with them, as a program for a glyph has it. */
    private fun program(vararg words: Any) = table {
        for (word in words) when (word) {
            is Int -> if (word in -107..107) writeByte(word + 139) else writeByte(28).also { shorts(word) }
            else -> writeByte(mapOf("move" to 21, "lines" to 6, "curve" to 8, "part" to 10, "shared" to 29, "back" to 11, "end" to 14, "hints" to 18, "mask" to 19).getValue(word as String))
        }
    }

    private fun curved(programs: Map<Char, ByteArray>, part: ByteArray, shared: ByteArray): ByteArray {
        val letters = LATIN.toSortedSet().map { programs[it] ?: programs.getValue('A') }
        val glyphs = index(program("end"), *letters.toTypedArray())
        val start = bytes(1, 0, 4, 2) + index("Test".toByteArray())
        val between = index() + index(shared)
        // The three numbers have five bytes each, so that nothing moves when they are known.
        fun number(value: Int) = table { writeByte(29).also { writeInt(value) } }
        val size = start.size + index(ByteArray(17)).size + between.size
        val own = number(6) + bytes(19)
        val font = number(size) + bytes(17) + number(own.size) + number(size + glyphs.size) + bytes(18)
        return start + index(font) + between + glyphs + own + index(part)
    }

    @Test
    fun `curves of an otf become those of a ttf`() {
        val quarter = program(0, 387, 313, 313, 387, 0, "curve", "back")
        val programs = mapOf(
            // The first number is how wide the letter is, which is said somewhere else too.
            'A' to program(50, 100, 0, "move", 400, 700, -400, "lines", "end"),
            'B' to program(1, 2, 3, 4, "hints", "mask") + bytes(0xC0) + program(0, 0, "move", -107, "part", -700, "lines", "end"),
            'C' to program(0, 0, "move", -107, "shared", "end"),
            'X' to program(0, 0, "move", 5, "part", "end"),
            'Y' to program(0, 0, "move", "end"),
        )
        val font = TestFont(more = mapOf("glyf" to null, "loca" to null, "CFF " to curved(programs, quarter, program(10, 20, 30, "lines", "back"))))
        val made = read(font)
        assertEquals(LATIN.filter { it !in "XY" }.toSortedSet().joinToString(""), made.letters, "without one that is damaged and one without a shape")
        assertEquals(listOf(Triple(100, 0, true), Triple(500, 0, true), Triple(500, 700, true), Triple(100, 700, true)), made.points('A'))
        assertEquals(100, made.left('A'))
        assertEquals(listOf(0, 0, 40, 20), made.edges('C'))

        val round = made.points('B')
        assertEquals(Triple(0, 0, true) to Triple(0, 700, true), round.first() to round.last())
        val curve = round.dropLast(1)
        assertEquals(Triple(700, 700, true), curve.last())
        // A quarter of a circle around (700, 0), and between two points on it no more than two units beside it.
        for ((from, via, to) in curve.windowed(3, 2)) {
            assertTrue(from.third && !via.third && to.third)
            val x = (from.first + 2 * via.first + to.first) / 4.0
            val y = (from.second + 2 * via.second + to.second) / 4.0
            assertTrue(abs(hypot(x - 700, y) - 700) < 2, "$x $y")
        }
    }

    /** Its right edge goes from 500 to 600 at the heaviest, and the next letter begins 60 later. */
    private fun varied(bends: ByteArray? = null): TestFont {
        val count = LATIN.toSet().size + 1
        val change = table {
            shorts(1, 8, 14, 0x2000)
            // Of three points: the lower left one, the upper right one, and the one where the next letter begins.
            write(bytes(3, 2, 0, 2, 3))
            writeByte(0x42).also { shorts(0, 100, 60) }
            write(bytes(0x82, 0))
        }
        val more = mapOf(
            "fvar" to table {
                shorts(1, 0, 16, 2, 1, 20, 2, 8)
                writeBytes("wght")
                shorts(100, 0, 400, 0, 900, 0, 0, 0)
                for (weight in listOf(650, 900)) shorts(0, 0, weight, 0)
            },
            "gvar" to table {
                shorts(1, 0, 1, 1, 0, 20 + 4 * (count + 1), count, 1, 0, 22 + 4 * (count + 1))
                for (glyph in 0..count) writeInt(change.size * maxOf(glyph - 1, 0))
                shorts(0x4000)
                repeat(count - 1) { write(change) }
            },
            "avar" to bends,
        )
        return TestFont(more = more)
    }

    @Test
    fun `one file has all weights`() {
        folder.put("fonts/test.otf", varied().bytes())
        val fonts = Fonts(Settings(Folder(folder.resolve("mangchi"), log)), log, listOf(folder.resolve("fonts"))) { "en_us" }
        assertEquals(listOf(400, 650, 900), fonts.all().get().single().weights)
        val made = listOf(400, 650, 900).map { read(varied(), it) }
        assertEquals(listOf(500, 550, 600), made.map { it.edges('A')[2] })
        assertEquals(listOf(100, 100, 100), made.map { it.edges('A')[0] })
        assertEquals(listOf(600, 630, 660), made.map { it.advance('A') })
        // Halfway to the heaviest is four fifths of the way for this one.
        val bent = varied(table { shorts(1, 0, 0, 1, 4, -0x4000, -0x4000, 0, 0, 0x2000, 0x3333, 0x4000, 0x4000) })
        assertEquals(580, read(bent, 650).edges('A')[2])
    }
}
