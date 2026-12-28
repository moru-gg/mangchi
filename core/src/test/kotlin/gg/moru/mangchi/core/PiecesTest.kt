package gg.moru.mangchi.core

import gg.moru.mangchi.core.PieceKind.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PiecesTest {
    private fun kinds(text: String) = Pieces.of(text).map { it.kind }

    private fun unlike(source: String, text: String) = Pieces.unlike(source, text)?.let { it.missing.map { piece -> piece.text } to it.tooMany.map { piece -> piece.text } }

    @Test
    fun `every part of a text is known for what it is, and nothing is lost`() {
        for ((text, kinds) in mapOf(
            "Consumes %s FE/t" to listOf(WORDS, VALUE, WORDS),
            "%1\$s of %2$,d (%.1f%%)" to listOf(VALUE, WORDS, NUMBER, WORDS, NUMBER, PERCENT, WORDS),
            "§a&lOn§r &#3AADE4now" to listOf(COLOR, STYLE, WORDS, END, WORDS, COLOR, WORDS),
            "Use $(item)a wrench$() on $(l:machines/press)it$(/l)$(br2)$(li)$(k:use), $(playername)/$" to
                listOf(WORDS, ITEM, WORDS, END, WORDS, LINK, WORDS, LINK, BREAK, BREAK, KEY, WORDS, PLAYER, END),
            "{player} pressed {key.jump}\\n<b>twice</b><br/>" to listOf(PLAYER, WORDS, KEY, BREAK, TAG, WORDS, TAG, BREAK),
            "Costs $5/$10 for R and D, < 3 of them" to listOf(WORDS),
            "<unnamed>" to listOf(WORDS),
            "Hello %player%, 5% off\nBye" to listOf(WORDS, PLAYER, WORDS, BREAK, WORDS),
        )) {
            assertEquals(kinds, kinds(text), text)
            assertEquals(text, Pieces.join(Pieces.of(text)))
        }
        assertEquals(emptyList(), Pieces.of(""))
    }

    @Test
    fun `a value that is moved goes on meaning the same`() {
        val (collect, count, space, item) = Pieces.of("Collect %s %s")
        assertEquals("Collect %s %s", Pieces.join(listOf(collect, count, space, item)))
        assertEquals("%2\$s %1\$s개를 모아요", Pieces.join(listOf(item, space, count, Piece("개를 모아요", WORDS))))
        val (part, _, whole) = Pieces.of("%.1f/%,d")
        assertEquals("%2$,d/%1$.1f", Pieces.join(listOf(whole, Piece("/", WORDS), part)))
        val numbered = Pieces.of("%2\$s is %1\$s")
        assertEquals("%1\$s is %2\$s", Pieces.join(numbered.reversed()))
    }

    @Test
    fun `a translation has the same values, colors and tags as the English`() {
        assertNull(unlike("Consumes %s FE/t", "%s FE/t 소비"))
        assertNull(unlike("%s of %s", "%2\$s 가운데 %1\$s"))
        assertNull(unlike("%1\$s and %1\$s", "%1\$s 둘"))
        assertEquals(listOf("%s") to emptyList(), unlike("Consumes %s FE/t", "소비"))
        assertEquals(emptyList<String>() to listOf("%s"), unlike("Consumes %s FE/t", "%s FE/t를 %s 소비"))
        assertNull(unlike("Took %1\$d of %2\$.1f ms", "%2\$s 가운데 %1\$s ms 걸렸어요"), "the game reads the one as the other")
        assertEquals(listOf("%x") to listOf("%s"), unlike("Took %x ms", "%s ms 걸렸어요"))
        assertEquals(listOf("§r") to listOf("§b"), unlike("§aOn§r", "§a§b켜짐"))
        assertEquals(listOf("$(item)") to emptyList(), unlike("a $(item)wrench$()", "렌치$()"))
        assertEquals(listOf("%%") to emptyList(), unlike("%s%% faster", "%s 더 빨라요"))
        assertEquals(emptyList<String>() to listOf("%s"), unlike("Quit", "%s 끝내기"))
    }

    @Test
    fun `lines may be broken anywhere, and a rainbow has as many colors as it has letters`() {
        assertNull(unlike("One long line", "긴\n한 줄"))
        assertNull(unlike("Two$(br)lines", "한 줄"))
        assertNull(unlike("§cR§6a§ei§an§bb§9o§5w", "§c무§6지§e개"))
        assertNotNull(unlike("§cR§6a§ei§an§bb§9o§5w", "§c무§0지§e개"))
        assertNotNull(unlike("§cRed §6and orange", "빨강과 주황"))
    }

    @Test
    fun `what somebody writes in begins with all that has to be in it`() {
        assertEquals("§a켜짐§r", Pieces.join(Pieces.begin("§aOn§r", "§a켜§b짐")))
        assertEquals("%1\$s 소비", Pieces.join(Pieces.begin("Consumes %s", "%1\$s 소비")))
        assertEquals("없음%s", Pieces.join(Pieces.begin("Consumes %s", "없음")))
    }

    /** What the game makes of it: with one that belongs to nothing it shows `%s` and all. */
    @Test
    fun `a sign for percent beside a value is written as the game reads it`() {
        assertEquals("%s 확률 50%%", Pieces.readable("50%% chance of %s", "%s 확률 50%"))
        assertEquals("50%% 확률", Pieces.readable("50%% chance", "50%% 확률"))
        assertEquals("50% 확률", Pieces.readable("50% chance", "50% 확률"))
        assertEquals("100% %s", Pieces.readable("100% of %s", "100% %s"))
        assertEquals("%2\$s 가운데 %1\$s", Pieces.readable("%1\$d of %2\$.1f", "%2\$.1f 가운데 %1\$d"))
    }
}
