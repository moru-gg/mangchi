package gg.moru.mangchi.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TextRowsTest {
    private fun row(key: String, source: String, shown: String = source, mod: String = key.split('.').getOrElse(1) { "" }) =
        TextRow(key, mod, if (key.startsWith("item.")) TextKind.ITEM else TextKind.OTHER, source, shown, shown != source, null)

    private val rows = TextRows(
        listOf(
            row("block.create.shaft", "Shaft", "축"),
            row("item.create.wrench", "Wrench", "렌치"),
            row("item.thermal.wrench", "Wrench", "렌치"),
            row("item.botany.wrench", "Wrench", "렌치"),
            row("block.thermal.machine", "Machine Frame", "기계 틀"),
            row("create.wrench.tip", "Right-click a machine to turn it. Sneak and right-click to take it down.", "기계를 우클릭하면 돌아가요. 웅크리고 우클릭하면 떼어 내요."),
            row("thermal.uses", "Consumes %s FE/t", "%s FE/t 소비"),
            row("create.stress", "Stress Impact: %s su at %s rpm", "응력 부하: %2\$s rpm에서 %1\$s su"),
            row("create.count", "%s left", "%s개 남음"),
            row("create.pieces", "%s pcs", "%s개"),
            row("create.collect", "You got %s", "%s을(를) 얻었어요"),
            row("create.two", "First line\nSecond line", "첫째 줄\n둘째 줄은 조금 더 길어요"),
            row("create.red", "§cDanger§r", "§c위험§r"),
            row("minecraft.on", "On", "켜짐", "minecraft"),
            row("thermal.on", "On", "켜짐"),
            row("create.mode", "Mode: ", "모드: "),
            row("botany.left", "A petal", mod = "botany"),
            row("create.arrow", "→"),
            row("create.any", "%s: %s"),
        ),
    )

    private fun find(drawn: String, vararg near: String) = rows.find(drawn, near.toList()).map { it.key }

    @Test
    fun `a text is found by all that it says`() {
        assertEquals(listOf("block.create.shaft"), find("축"))
        assertEquals(listOf("create.red"), find("위험"))
        assertEquals(listOf("create.red"), find("§c위험§r"))
        assertEquals(listOf("create.arrow"), find("→"))
        assertEquals(listOf("botany.left"), find("A PETAL"))
        assertEquals("block.create.shaft", find("Shaft").single(), "in English too, for that is what stands there while somebody holds the key")
        assertEquals(emptyList(), find("망치"))
        assertEquals(emptyList(), find(" "))
        assertEquals("축", rows["block.create.shaft"]?.shown)
        assertNull(rows["block.create.none"])
    }

    @Test
    fun `of several with one name it is that of the mod whose texts stand beside it`() {
        assertEquals(3, find("렌치").size)
        assertEquals("item.thermal.wrench", find("렌치", "기계 틀", "렌치", "알 수 없는 글").first())
        assertEquals("item.create.wrench", find("렌치", "축", "위험").first())
        assertEquals("thermal.on", find("켜짐", "기계 틀").first())
        assertEquals("item.botany.wrench", find("렌치 (Wrench)", "A petal").first())
        assertEquals(3, find("렌치 (Wrench)").size)
    }

    /** The book of Botania in 1.16.5: its name is not the first of these by its key, nor the shortest. */
    private val lexicon = listOf("botania.nei.lexica", "item.botania.lexicon", "botania.entry.lexicon", "item.botania.lexicon.bevo", "item.botania.lexicon.saice")

    @Test
    fun `of several with the same words it is the one that the game took for this frame`() {
        val rows = TextRows(lexicon.map { row(it, "Lexica Botania", "보타니아 사전", "botania") } + row("botania.edition", "Writer's Edition", "집필자 에디션", "botania"))
        val near = listOf("보타니아 사전", "집필자 에디션")
        for (key in lexicon) {
            val found = rows.find("보타니아 사전", near, listOf("botania.edition", key, "key.of.nobody")).map { it.key }
            assertEquals(key, found.first())
            assertEquals(lexicon.toSet(), found.toSet(), "the others may be chosen as well")
            assertEquals(key, rows.find("Lexica Botania", near, listOf(key)).first().key, "while somebody holds the key for the original")
        }
        assertEquals(lexicon.reversed(), rows.find("보타니아 사전", near, lexicon.reversed()).map { it.key }, "taken more than once")
        assertEquals("item.botania.lexicon", rows.find("보타니아 사전", near).first().key, "rather a thing when nobody knows")

        rows.show(mapOf("item.botania.lexicon" to "내 사전"))
        assertEquals(listOf("item.botania.lexicon"), rows.find("내 사전", near, listOf("item.botania.lexicon")).map { it.key })
    }

    @Test
    fun `what was taken with a value in it is likelier than all of another text, but not a name that is only a part`() {
        val rows = TextRows(
            listOf(
                row("block.create.stairs", "%s Stairs", "%s 계단"), row("item.other.marble", "Marble", "대리석"),
                row("block.minecraft.marble_stairs", "Marble Stairs", "대리석 계단"),
            ),
        )
        fun first(vararg asked: String) = rows.find("대리석 계단", emptyList(), asked.toList()).first().key
        assertEquals("block.create.stairs", first("item.other.marble", "block.create.stairs"))
        assertEquals("block.minecraft.marble_stairs", first("item.other.marble"), "a mod may have kept that one since its start")
        assertEquals("block.minecraft.marble_stairs", first())
    }

    @Test
    fun `a text of the modpack is likelier than one that the game has and did not take`() {
        val quest = TextRow("moru.shown.0123456789abcdef", "", TextKind.QUEST, "Book", "책", true, null)
        val rows = TextRows(listOf(row("item.minecraft.book", "Book", "책"), row("gui.done", "Done", "완료", "minecraft"), quest))
        fun first(vararg asked: String) = rows.find("책", emptyList(), asked.toList()).first().key
        assertEquals(quest.key, first("gui.done"))
        assertEquals("item.minecraft.book", first("gui.done", "item.minecraft.book"))
    }

    @Test
    fun `any words would do for a text that is mostly values, so there a name or a number has to stand`() {
        val rows = TextRows(
            listOf(
                row("gui.some.config", "%s Config", "%s 설정"), row("gui.some.of", "%s (%s)"),
                row("item.other.wrench", "Wrench", "렌치"), row("gui.other.translation", "Translation", "번역"),
                row("gui.other.settings", "Settings", "설정"), row("gui.some.modes", "Modes", "방식"), row("gui.some.speed", "Speed: %s", "속도: %s"),
            ),
        )
        fun find(drawn: String) = rows.find(drawn, emptyList()).map { it.key }
        assertEquals(listOf("gui.some.config", "item.other.wrench"), find("렌치 설정"))
        assertEquals(listOf("gui.some.config"), find("방식 설정"), "of the same mod")
        assertEquals("gui.some.speed", find("속도: 1.5k").first())
        assertEquals("gui.some.speed", find("속도: 빠").first(), "most of it is written there")
        assertEquals(emptyList(), find("번역 설정"), "another one that no row has, though it is made of two that some have")
        assertEquals(listOf("gui.other.settings", "gui.other.translation"), find("설정 / 번역 (3)").sorted())
    }

    @Test
    fun `a text is found by a line of it`() {
        assertEquals(listOf("create.two"), find("첫째 줄"))
        assertEquals(listOf("create.two"), find("첫째 줄 둘째 줄은 조금 더 길어요"))
        assertEquals("create.wrench.tip", find("웅크리고 우클릭하면").first())
        assertEquals("create.wrench.tip", find("기계를 우클릭하면 돌아가요.").first())
        assertEquals("create.two", find("조금 더 길어요").first())
    }

    @Test
    fun `and with its values in it`() {
        assertEquals("thermal.uses", find("40 FE/t 소비").first())
        assertEquals("thermal.uses", find("1,000 FE/t 소비").first())
        assertEquals("create.stress", find("응력 부하: 16 rpm에서 1,024 su").first())
        assertEquals("create.pieces", find("20개").first())
        assertEquals("create.count", find("20개 남음").first(), "the one that has more of it")
        assertEquals("create.stress", find("부하: 16 rpm에서").first(), "a line of it was broken off")
        assertEquals(mapOf(1 to "1,024", 2 to "16"), rows.values(rows["create.stress"]!!, "응력 부하: 16 rpm에서 1,024 su"))
        assertEquals(emptyMap(), rows.values(rows["create.stress"]!!, "응력 부하"))
    }

    /** 「을(를)」 belongs to the text and not to the name before it. */
    @Test
    fun `a particle behind a value belongs to the text`() {
        assertEquals(listOf("create.collect", "item.create.wrench"), find("렌치을(를) 얻었어요", "축").take(2))
        assertEquals(mapOf(1 to "렌치"), rows.values(rows["create.collect"]!!, "렌치을(를) 얻었어요"))
    }

    @Test
    fun `names are found in what a mod has put together`() {
        assertEquals("block.thermal.machine", find("[기계 틀] x3").first())
        assertEquals(setOf("create.mode", "minecraft.on", "thermal.on"), find("모드: 켜짐").toSet())
        assertEquals("item.create.wrench", find("렌치를 드세요", "축").first())
        assertEquals(emptyList(), find("축구"), "that is another word")
        assertTrue(find("켜짐 ".repeat(40) + "렌치").size <= 20)
    }

    @Test
    fun `the same English in the same mod is the same text`() {
        val rows = TextRows(listOf(row("block.create.a", "Gear", "톱니"), row("item.create.a", "Gear", "기어"), row("item.other.a", "Gear", "기어")))
        assertEquals(listOf("block.create.a", "item.create.a"), rows.same(rows["item.create.a"]!!).map { it.key })
        val strange = row("item.create.none", "Nothing")
        assertEquals(listOf(strange), rows.same(strange))
    }

    @Test
    fun `what somebody has put in is what the game shows and what is found`() {
        rows.show(mapOf("item.create.wrench" to "스패너", "thermal.uses" to "틱마다 %s FE", "unknown" to "없음"))
        assertEquals("스패너", rows["item.create.wrench"]!!.shown)
        assertEquals("렌치", rows["item.create.wrench"]!!.translation)
        assertEquals(listOf("item.create.wrench"), find("스패너"))
        assertEquals("thermal.uses", find("틱마다 40 FE").first())
        assertEquals("item.create.wrench", find("스패너를 드세요").first())
        assertEquals("item.create.wrench", find("렌치", "축").last(), "it may still stand somewhere")
        assertEquals("스패너", rows.all[1].shown)

        rows.show(mapOf("thermal.uses" to "틱마다 %s FE"))
        assertEquals("렌치", rows["item.create.wrench"]!!.shown)
        assertEquals(emptyList(), find("스패너"))
    }

    /** Of these no text has spaces between its words. */
    @Test
    fun `a broken line is found in Japanese and Chinese too`() {
        val rows = TextRows(
            listOf(
                row("a.x.tip", "Right-click a machine to turn it.", "機械を右クリックすると回転します。しゃがんで右クリックすると取り外せます。"),
                row("a.x.got", "You got %s", "%sを手に入れました"),
                row("item.x.wrench", "Wrench", "レンチ"),
            ),
        )
        assertEquals("a.x.tip", rows.find("しゃがんで右クリックすると取り", emptyList()).first().key)
        assertEquals("a.x.got", rows.find("レンチを手に入れました", emptyList()).first().key)
        assertEquals("item.x.wrench", rows.find("レンチを使う", emptyList()).first().key)
    }
}
