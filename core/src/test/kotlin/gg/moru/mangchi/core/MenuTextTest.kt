package gg.moru.mangchi.core

import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.jupiter.api.assertTimeoutPreemptively

/** The pieces are those the app finds in the same texts; what it wrote down a translation for is found by them. */
class MenuTextTest {
    private fun pieces(text: String) = ArrayList<String>().also { found -> MenuText.translated(text) { "$it ".also { _ -> found += it } } }

    private fun markdown(text: String) = ArrayList<String>().also { found -> MenuText.translatedMarkdown(text) { "$it ".also { _ -> found += it } } }

    @Test
    fun `a button says something between its colours and values`() {
        assertEquals("&6«Start game»  ", MenuText.translated("&6Start game  ") { "«$it»" })
        assertEquals(listOf("Welcome,", "Ready = set"), pieces("Welcome, %playername%!%n%Ready = set"))
        assertEquals(listOf("Look around"), pieces("\"Look around\""))
        assertEquals(listOf("Mods:"), pieces("Mods: {\"placeholder\":\"loadedmods\"}"))
        assertEquals(listOf("RAM used of", "MB"), pieces("{\"placeholder\":\"calc\",\"values\":{\"expression\":\"{\"placeholder\":\"usedram\"} / 1024\"}} RAM used of \$\$total:ram MB"))
        assertEquals(listOf("first", "second"), pieces("first\nsecond"))
    }

    @Test
    fun `what is no text stays`() {
        for (text in listOf(
            "", "  ", "%local:menu.play%", "/say Keep this", "\"/say Keep this\"", "[source:local]/config/fancymenu/assets/hint.txt",
            "https://example.org/Mines_(deep)", "minecraft:stone", "1.20.1", "{\"placeholder\":\"playername\"}", "{open", "&6&l",
        )) assertSame(text, MenuText.translated(text) { error(it) })
    }

    @Test
    fun `Markdown keeps its marks and links`() {
        val text = "^^^%n%# Welcome%n%Watch for **danger**%n%{\"placeholder\":\"calc\",\"values\":{\"expression\":\"{\"placeholder\":\"maxram\"} / 1024\"}}%n%" +
            "[Wiki](https://example.org/Caves_(world))%n%https://example.org/Mines_(deep)%n%/say Do not change this example command%n%Ready with \$\$pack:rank%n%^^^"
        // As the element has it, whose lines are apart.
        for (it in listOf(text, text.replace("%n%", "\n"))) {
            assertEquals(listOf("Welcome", "Watch for ${STRONG}danger$STRONG", "Wiki", "Ready with"), markdown(it))
        }
        assertEquals("# «Welcome»\n  - «one»\n1. «two - three»", MenuText.translatedMarkdown("# Welcome\n  - one\n1. two - three") { "«$it»" })
    }

    /** Translations by what they are for. */
    private fun menu(text: String, vararg known: Pair<String, String>) = MenuText.translatedMarkdown(text) { known.toMap()[it] ?: it }

    @Test
    fun `a sentence goes on through its links`() {
        val text = "## Welcome!\n\nPlease view the latest changelog [here](https://example.org/a_(b)?x=1&y=2). Ask us on Discord!\n[2.0](click:log) Read on [the wiki](https://example.org)\n\n[&eAsk](https://example.org/a) | [Play](click:play)"
        val sentence = "Please view the latest changelog <md-link to=\"https://example.org/a_(b)?x=1&#38;y=2\">here</md-link>. Ask us on Discord!"
        val last = "<md-link to=\"click:log\">2.0</md-link> Read on <md-link to=\"https://example.org\">the wiki</md-link>"
        assertEquals(listOf("Welcome!", sentence, last, "Ask", "Play"), markdown(text))
        assertEquals(
            "## Welcome!\n\n최신 변경 사항은 [여기](https://example.org/a_(b)?x=1&y=2)에서 확인해 주세요.\n[위키](https://example.org)에서 [2.0](click:log) 더 읽기\n\n[&e묻기](https://example.org/a) | [Play](click:play)",
            menu(
                text,
                sentence to "최신 변경 사항은 <md-link to=\"https://example.org/a_(b)?x=1&#38;y=2\">여기</md-link>에서 확인해 주세요.",
                last to "<md-link to=\"https://example.org\">위키</md-link>에서 <md-link to=\"click:log\">2.0</md-link> 더 읽기",
                "Ask" to "묻기",
            ),
        )
    }

    @Test
    fun `a sentence goes on through its colours`() {
        // Those at its ends stay with their words, for the words may go elsewhere.
        assertEquals(listOf("&eOpen chests&r by hand. Some &lgood ones&r", "are hidden"), pieces("&eOpen chests&r by hand. Some &lgood ones&r%n%&aare hidden&f"))
        // One colour for all of it is no part of it, nor is that of the next one.
        assertEquals(listOf("Start game"), pieces("&l&6Start game&r"))
        assertEquals(listOf("&fA &chard&f way", "left"), pieces("&fA &chard&f way &6{\"placeholder\":\"ram\"}&r left"))
        assertEquals(listOf("Read this"), markdown("**Read this**"))

        val blue = "<md-keep raw=\"&#37;#55FFFF&#37;\"/>"
        val end = "<md-keep raw=\"&#37;#&#37;\"/>"
        val sentence = "Hold $blue${STRONG}T$STRONG$end to fix <md-keep raw=\"&#38;x\"/>it!"
        val text = "Hold %#55FFFF%**T**%#% to fix &xit!"
        assertEquals(listOf(sentence), markdown(text))
        assertEquals("고치려면 %#55FFFF%**T**%#%를 &x누르세요!", menu(text, sentence to "고치려면 $blue${STRONG}T$STRONG${end}를 <md-keep raw=\"&#38;x\"/>누르세요!"))
        assertEquals("누르고 있기 %#55FFFF%**T**%#% 고치려면 &x그거!", menu(text, "Hold" to "누르고 있기", "to fix" to "고치려면", "it!" to "그거!"))
    }

    @Test
    fun `a translation from before that has the pieces of a sentence`() {
        val text = "See the changelog [here](https://example.org/a_(b)). ![a cat](https://example.org/cat.png)"
        val pieces = arrayOf("See the changelog" to "변경 사항을 보세요")
        assertEquals("변경 사항을 보세요 [here](https://example.org/a_(b)). ![a cat](https://example.org/cat.png)", menu(text, *pieces))
        assertEquals("변경 사항을 보세요 [여기](https://example.org/a_(b)). ![a cat](https://example.org/cat.png)", menu(text, *pieces, "here" to "여기"))
        assertEquals("[**최신** 기록](https://example.org)", menu("[**latest** log](https://example.org)", "latest" to "최신", "log" to "기록"))
        assertEquals("[기록 **최신**](https://example.org)", menu("[**latest** log](https://example.org)", "${STRONG}latest$STRONG log" to "기록 ${STRONG}최신$STRONG"))
    }

    @Test
    fun `a translation brings no link of its own`() {
        val sentence = "Look <md-link to=\"https://example.org\">here</md-link>"
        for (other in listOf(
            "<md-link to=\"https://example.com\">여기</md-link>를 보세요", "[여기](https://example.com)", "example.com을 보세요",
            "<md-link to=\"https://example.org\">여기</md-link>나 [여기](https://example.com)를 보세요",
            "<md-link to=\"https://example.org\">여기</md-link> <md-keep raw=\"[여기](https://example.com)\"/>",
        )) assertEquals("Look [here](https://example.org)", menu("Look [here](https://example.org)", sentence to other, "Look" to other), other)
    }

    @Test
    fun `a whole text may be put another way, with what it had in it`() {
        val text = "**Welcome, %playername%!**%n%Look [here](https://example.org) for more than {\"placeholder\":\"loadedmods\"} mods."
        assertTrue(MenuText.isLike(text, "%playername%님, 환영해요!\n모드가 {\"placeholder\":\"loadedmods\"}개보다 많으면%n%&e[여기](https://example.org)&r를 보세요."))
        for (other in listOf(
            "환영해요! [여기](https://example.org) {\"placeholder\":\"loadedmods\"}",
            "%playername% [여기](https://example.com) {\"placeholder\":\"loadedmods\"}",
            "%playername% [여기](https://example.org) {\"placeholder\":\"loadedmods\"} ![](https://example.com/a.png)",
            "%playername% [여기](https://example.org) {\"placeholder\":\"loadedmods\"} {\"placeholder\":\"webtext\"}",
        )) assertFalse(MenuText.isLike(text, other), other)
    }

    @Test
    fun `an element may have Markdown turned off`() {
        assertEquals("- 하나", MenuText.translatedMarkdown("- one") { if (it == "- one") "- 하나" else it })
        assertEquals("- 둘", MenuText.translatedMarkdown("- two") { if (it == "two") "둘" else it })
    }

    @Test
    fun `an endless word does not hold up the game`() {
        val texts = listOf("Play".repeat(10_000), "a.b.c".repeat(4_000), "stone-".repeat(8_000), "a:".repeat(8_000))
        assertTimeoutPreemptively(Duration.ofSeconds(5)) {
            for (text in texts) assertEquals(text, MenuText.translatedMarkdown(text) { it })
        }
    }

    private companion object {
        const val STRONG = "<md-keep raw=\"**\"/>"
    }
}
