package gg.moru.mangchi.core

import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class FontsTest {
    @TempDir
    lateinit var folder: Path

    private val log = Said()
    private var language = "ko_kr"

    @AfterTest
    fun close() = threads().forEach { it.join(10_000) }

    private fun threads() = Thread.getAllStackTraces().keys.filter { it.name == "${About.ID} fonts" }

    private fun fonts() = Fonts(Settings(Folder(folder.resolve("mangchi"), log)), log, listOf(folder.resolve("none"), folder.resolve("fonts"))) { language }

    private fun Fonts.names() = all().get().joinToString { "${it.name} ${it.weights}${if (it.hasLanguage) "" else " in part"}" }

    private fun Fonts.read(choice: FontChoice, scale: Int = 2, reader: FontReader = FontReader.STB): GameFont? {
        use(choice)
        return load(scale, reader)
    }

    private fun put(name: String, font: TestFont) = folder.put("fonts/$name", font.bytes())

    @Test
    fun `nothing is looked for and nothing is written as long as nobody chooses a font`() {
        put("test.ttf", TestFont())
        val fonts = fonts()
        assertNull(fonts.choice)
        assertNull(fonts.load(2, FontReader.STB))
        assertEquals(emptyList(), threads())
        assertFalse(Files.exists(folder.resolve("mangchi")))
    }

    @Test
    fun `a family has its name in the player's language, and as many weights as it has files`() {
        val names = mapOf(ENGLISH to "Test Gothic", KOREAN to "시험 고딕")
        put("a/regular.ttf", TestFont(names, "$LATIN$HANGUL"))
        put("a/bold.TTF", TestFont(names, "$LATIN$HANGUL", weight = 7))
        put("a/italic.ttf", TestFont(names, "$LATIN$HANGUL", weight = 500, style = 1))
        put("latin.otf", TestFont(mapOf(ENGLISH to "Latin")))
        val fonts = fonts()
        assertEquals("Latin [400] in part, 시험 고딕 [400, 700]", fonts.names())
        fonts.use(FontChoice("시험 고딕"))
        language = "en_us"
        assertEquals("Latin [400], Test Gothic [400, 700]", fonts.names())
        assertEquals("Test Gothic", fonts.choice?.name, "the one that was chosen has the name it has in the list")
    }

    @Test
    fun `each font of a collection can be chosen`() {
        val file = TestFont.collection(TestFont(mapOf(ENGLISH to "One"), "$LATIN$HANGUL"), TestFont(mapOf(ENGLISH to "Two"), "${LATIN}é"))
        folder.put("fonts/both.ttc", file)
        val fonts = fonts()
        assertEquals("One [400], Two [400] in part", fonts.names())
        assertEquals("$LATIN$HANGUL".toSortedSet().joinToString(""), ReadFont(fonts.read(FontChoice("One"))!!.file).letters)
        assertEquals("${LATIN}é".toSortedSet().joinToString(""), ReadFont(fonts.read(FontChoice("Two"))!!.file).letters)
    }

    @Test
    fun `files that make no sense are passed over`() {
        val right = TestFont().bytes()
        folder.put("fonts/right.ttf", right)
        folder.put("fonts/empty.ttf", "")
        folder.put("fonts/half.ttf", right.copyOf(right.size / 2))
        folder.put("fonts/text.otf", "this is no font at all, whatever it is called")
        folder.put("fonts/many.ttc", table { writeBytes("ttcf").also { shorts(1, 0, 0x7FFF, 0xFFFF) } })
        put("signs.ttf", TestFont(mapOf(ENGLISH to "Signs"), encoding = 0))
        put("nameless.ttf", TestFont(emptyMap()))
        put("hidden.ttf", TestFont(mapOf(ENGLISH to ".Hidden")))
        assertEquals("Test [400] in part", fonts().names())
        assertEquals(emptyList(), log.lines)
    }

    /** Mods and packs draw their pictures as letters, and some letters are nothing but room. */
    @Test
    fun `pictures, room and lines stay the game's`() {
        put("test.ttf", TestFont(letters = "$LATIN \u00A0\u200B\uE000\uF8FF\u2588\u2500★", glyphs = mapOf('B' to ByteArray(0))))
        val font = ReadFont(fonts().read(FontChoice("Test"))!!.file)
        assertEquals("$LATIN★".filter { it != 'B' }.toSortedSet().joinToString(""), font.letters)
    }

    @Test
    fun `a letter is as large as the game's own, and on the same line, whatever the file says`() {
        for ((square, capital, hangul) in listOf(Triple(1000, 700, 900), Triple(2048, 1466, 1500), Triple(256, 128, 256))) {
            put("test.ttf", TestFont(letters = "$LATIN$HANGUL", square = square, tall = { if (it in HANGUL) hangul else capital }))
            for (scale in 1..8) for (reader in listOf(FontReader.STB, FontReader.FREETYPE)) for ((code, letter, tall) in listOf(Triple("en_us", 'H', capital), Triple("ko_kr", '한', hangul))) {
                language = code
                val font = fonts().read(FontChoice("Test"), scale, reader)!!
                val file = ReadFont(font.file)
                val pixel = 1 / font.oversample
                val said = "$letter of $square units at $scale for $reader"
                assertTrue(abs(font.size * tall / square - 7) <= if (reader == FontReader.STB) 0.001f else pixel / 2, said)
                assertEquals(tall, file.edges(letter)[3], said)
                if (reader == FontReader.STB) {
                    // It makes the letters so large that all from the highest to the lowest place takes the size.
                    assertEquals(square, file.ascent - file.descent, said)
                    assertEquals(7f, font.size * file.ascent / square - 3, 0.01f, said)
                } else {
                    assertEquals(0f, font.size * font.oversample % 1, "$said: whole pixels")
                }
            }
        }
    }

    @Test
    fun `somebody can have it larger, higher and heavier`() {
        put("test.ttf", TestFont())
        put("bold.ttf", TestFont(weight = 700, tall = { 350 }))
        val fonts = fonts()
        language = "en_us"
        assertEquals(15f, fonts.read(FontChoice("Test", size = 150))!!.size)
        assertEquals(20f, fonts.read(FontChoice("Test", weight = 600))!!.size, "the nearest there is")
        val higher = fonts.read(FontChoice("Test", lift = 8))!!
        assertEquals(6f, higher.size * ReadFont(higher.file).ascent / 1000 - 3, 0.01f)
        assertEquals(-1f, fonts.read(FontChoice("Test", lift = 8), reader = FontReader.FREETYPE)!!.shift)
        fonts.use(FontChoice("Test", 400, 900, -99))
        assertEquals(listOf(150, -16), fonts.choice!!.let { listOf(it.size, it.lift) })
    }

    /** The game until 1.20.4 moves a letter by its left edge twice. */
    @Test
    fun `letters stand one behind the other in whole pixels`() {
        put("test.ttf", TestFont())
        language = "en_us"
        val old = fonts().read(FontChoice("Test"), 3)!!
        assertEquals(0, ReadFont(old.file).left('H'))
        // 600 units of 1000 are 18 pixels of a letter that is 30 wide.
        assertEquals(600, ReadFont(old.file).advance('H'))
        val odd = fonts().read(FontChoice("Test", size = 85), 3)!!
        assertEquals(15f, odd.size * 3 * ReadFont(odd.file).advance('H') / 1000, 0.05f)
        assertEquals(100, ReadFont(fonts().read(FontChoice("Test"), 3, FontReader.FREETYPE)!!.file).left('H'))
    }

    /** What draws them for the game until 1.12 knows only letters that are drawn themselves, and an older table of them. */
    @Test
    fun `a letter that is made of others is one of its own there`() {
        val plain = TestFont()
        val joined = table { shorts(-1, 0, 0, 0, 0, 0x23, plain.glyph('H'), 10, 0, 0x03, plain.glyph('Y'), 500, 20) }
        put("test.ttf", TestFont(letters = "$LATIN$HANGUL", glyphs = mapOf('Y' to box(300), 'Z' to joined)))
        val font = fonts().read(FontChoice("Test", lift = 4), 3, FontReader.MANGCHI)!!
        val file = ReadFont(font.file)
        assertEquals("$LATIN$HANGUL".toSortedSet().joinToString(""), file.letters)
        assertEquals(listOf(110, 0, 1000, 700), file.edges('Z'))
        assertEquals(listOf(10f, 3f, -0.5f), listOf(font.size, font.oversample, font.shift))
    }

    /** What draws them in the game believes all that a file says, and would end with it. */
    @Test
    fun `a damaged glyph is a letter that isn't there`() {
        val whole = box(700)
        fun of(vararg parts: Int) = table {
            shorts(-1, 0, 0, 500, 700)
            parts.forEachIndexed { i, part -> shorts(if (i == parts.size - 1) 0x03 else 0x23, part, 10, 0) }
        }
        val plain = TestFont()
        val glyphs = mapOf(
            'A' to whole.copyOf(20),
            'B' to whole.clone().also { it[10] = 0x7F },
            'C' to whole.clone().also { it[13] = 0x7F },
            'X' to of(plain.glyph('X')),
            'Y' to of(plain.glyph('Z'), plain.glyph('H')),
            'Z' to of(plain.glyph('Y')),
            'a' to of(9999),
            'b' to of(plain.glyph('H'), plain.glyph('c')),
            'x' to of(plain.glyph('A')),
        )
        put("test.ttf", TestFont(glyphs = glyphs))
        val font = ReadFont(fonts().read(FontChoice("Test"))!!.file)
        assertEquals("$LATIN".filter { it !in "ABCXYZax" }.toSortedSet().joinToString(""), font.letters)
        assertEquals(listOf(0, 0, 500, 700), font.edges('b'))
        assertEquals(emptyList(), log.lines)
    }

    @Test
    fun `a font that is gone is told once, and the choice stays`() {
        put("test.ttf", TestFont())
        val fonts = fonts()
        assertNull(fonts.read(FontChoice("Gone", 700, 120, 4)))
        assertNull(fonts.load(3, FontReader.STB))
        assertTrue(fonts.isMissing)
        assertEquals("Gone", fonts.choice?.name)
        assertEquals(1, log.lines.size)
        assertNotNull(fonts.read(FontChoice("Test")))
        assertFalse(fonts.isMissing)
    }

    @Test
    fun `the choice is in the settings, and the game's own font takes it out again`() {
        put("test.ttf", TestFont())
        folder.put("mangchi/settings.json", """{"format":1,"key":"F6"}""")
        fun said() = threads().forEach { it.join(10_000) }.let { String(Files.readAllBytes(folder.resolve("mangchi/settings.json"))) }
        fonts().use(FontChoice("Test", 700, 110, -3))
        assertEquals("""{"format":1,"key":"F6","font":{"name":"Test","weight":700,"size":110,"lift":-3}}""", said())
        val later = fonts()
        assertEquals(listOf("Test", 700, 110, -3), later.choice!!.let { listOf(it.name, it.weight, it.size, it.lift) })
        later.use(null)
        assertEquals("""{"format":1,"key":"F6"}""", said())
        assertNull(fonts().choice)
    }

    private companion object {
        const val HANGUL = "가글뷁한힣"
    }
}
