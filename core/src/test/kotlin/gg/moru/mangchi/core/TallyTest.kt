package gg.moru.mangchi.core

import java.nio.file.Files
import java.nio.file.Path
import java.util.function.Supplier
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TallyTest {
    private val folder: Path = Files.createTempDirectory("tally")
    private val log = Said()
    private val kept = Folder(folder.resolve(About.ID), log)
    private val game = Game(Loader.FORGE, "1.20.1", folder, log)

    @AfterTest
    fun `the library is there`() {
        TestLines.isMissing = false
        assertEquals(emptyList(), log.lines.filter { "could not" in it })
    }

    private fun mod(id: String, vararg files: Pair<String, Any>) =
        folder.put("mods/$id.jar", zip("META-INF/mods.toml" to "[[mods]]\nmodId=\"$id\"\n", *files))

    private fun lang(vararg lines: Pair<String, String>) = StringBuilder().also { Json.write(lines.toMap(), it) }.toString()

    private fun find(code: Map<String, Map<String, String>>? = emptyMap()) = Tally.find(game, Places(game, "ko_kr"), "ko_kr", code, kept)

    /** For each namespace how many lines there are, how many of them [files] have and how many were there before. */
    private fun Tally.with(vararg files: Pair<String, String>): Map<String, String> {
        val pack = Pack.Builder().apply { for ((path, text) in files) add(path, text) }.build()
        return parts(pack, "ko_kr").associate { it.namespace to "${it.lines} ${it.ours} ${it.own}" }
    }

    private fun shown(vararg lines: String) =
        "assets/${About.ID}/lang/ko_kr.json" to lang(*lines.map { "moru.shown.${SourceHash.hex(it)}" to "번역" }.toTypedArray())

    @Test
    fun `a line counts once, as the highest pack that is on has it`() {
        mod(
            "one", "assets/one/lang/en_us.json" to lang("sword" to "Old sword", "bow" to "Long bow", "axe" to "Stone axe", "of" to "%s"),
            "assets/one/lang/ko_kr.json" to lang("sword" to "오래된 검", "bow" to "Long bow", "axe" to "돌도끼"),
        )
        folder.put("kubejs/assets/one/lang/en_us.json", lang("sword" to "Kube sword"))
        folder.put("resourcepacks/on.zip", zip("assets/one/lang/en_us.json" to lang("axe" to "§a%s", "hat" to "A hat"), "assets/one/lang/ko_kr.json" to lang("hat" to "모자")))
        folder.put("resourcepacks/off.zip", zip("assets/one/lang/en_us.json" to lang("shoe" to "A shoe")))
        folder.put("options.txt", "lang:ko_kr\nresourcePacks:[\"vanilla\",\"file/on.zip\",\"file/gone.zip\"]\n")
        // The Korean name of the sword is that of the old one, so the game shows the new English one.
        assertEquals(mapOf("one" to "3 1 1"), find().with("assets/one/lang/ko_kr.json" to lang("sword" to "Kube sword", "bow" to "긴 활", "gone" to "없음")))
        assertEquals(mapOf("one" to "3 1 1"), find().with("assets/one/lang/ko_kr.json" to lang("sword" to "큐브 검")))
        assertEquals(mapOf("one" to "3 1 1"), find().with("assets/one/lang/ko_kr.json" to lang("sword" to "Kube sword", "${Join.SAME}sword" to "")))
    }

    @Test
    fun `what the game says itself, notes and we do not count`() {
        game.lines = Supplier { lang("item.minecraft.stone" to "Stone").byteInputStream() }
        mod(
            "one", "assets/one/lang/en_us.json" to lang(
                "a" to "A sword", "_comment" to "Items of ours", "a._note" to "For translators", "a._230.name" to "Thorium", "item.minecraft.stone" to "A rock",
            ),
            "assets/minecraft/lang/en_us.json" to lang("item.minecraft.stone" to "A rock", "item.minecraft.rock" to "A new one"),
            "assets/${About.ID}/lang/en_us.json" to lang("key" to "Our own key"),
        )
        assertEquals(mapOf("minecraft" to "1 0 0", "one" to "2 0 0"), find().with())
    }

    @Test
    fun `books, menus and data count by their lines`() {
        fun page(language: String, name: String) = "assets/one/patchouli_books/b/$language/$name.json"
        mod(
            "one", page("en_us", "half") to "First\nSecond\n3", page("ko_kr", "half") to "첫째\nSecond\n3", page("en_us", "ours") to "First\nSecond",
            page("en_us", "laid") to "First\nSecond\nThird", "data/one/advancements/a.json" to "Stone age\nMine stone",
            "META-INF/jars/lib.jar" to "nothing of a mod",
        )
        folder.put("kubejs/${page("ko_kr", "laid")}", "첫째\n둘째\n셋째")
        folder.put("config/fancymenu/customization/title.txt", "Play now")
        folder.put("resourcepacks/on.zip", zip("data/one/advancements/b.json" to "Nobody reads this"))
        folder.put("datapacks/more.zip", zip("data/more/advancements/c.json" to "Bronze age"))
        folder.put("options.txt", "resourcePacks:[\"file/on.zip\"]\n")
        val tally = find()
        assertEquals(mapOf("" to "2 0 0", "one" to "9 0 4"), tally.with())
        assertEquals(mapOf("" to "2 1 0", "one" to "9 3 4"), tally.with(page("ko_kr", "ours") to "첫째\n둘째", page("ko_kr", "gone") to "없음", shown("Play now", "Stone age")))
        assertEquals(emptySet(), tally.unknown)
    }

    @Test
    fun `what has no page of its own counts by its words`() {
        mod(
            "one", "assets/one/patchouli_books/b/book.json" to "The book\nAll there is", "assets/one/patchouli_books/b/en_us/a.json" to "First",
            // Only a mod that takes it out of its own jar finds it.
            "assets/one/beasts/en_US/fox.txt" to "A fox", "assets/one/songs/en_us/owl.md" to "An owl\nhoots",
        )
        val tally = find()
        assertEquals(mapOf("one" to "6 3 0"), tally.with(shown("The book", "A fox", "An owl", "First")))
        assertEquals(mapOf("one" to "6 2 0"), tally.with("assets/one/songs/ko_kr/owl.md" to "부엉이가\n울어요"))
    }

    @Test
    fun `a mod's own page that takes nothing of ours is there as it is`() {
        fun page(language: String, name: String) = "assets/one/patchouli_books/b/$language/$name.json"
        val fox = """[{"text": "It runs."}, {"text": "It sleeps."}]}"""
        mod(
            "one", page("en_us", "old") to "{\"name\": \"Fox\", \"pages\":\n$fox", page("ko_kr", "old") to "{\"name\": \"여우\", \"pages\":\n\n[{\"type\": \"image\"}]}",
            page("en_us", "half") to "{\"name\": \"Fox\", \"pages\":\n$fox", page("ko_kr", "half") to "{\"name\": \"여우\", \"pages\":\n$fox",
        )
        assertEquals(mapOf("one" to "4 0 3"), find().with())
    }

    @Test
    fun `a page that lies in more than one place counts once`() {
        val page = "assets/one/patchouli_books/b/en_us/a.json"
        mod("one", page to "First\nSecond")
        mod("two", page to "First\nSecond", "assets/oracle_index/books/two/.assets/two/lang/en_us.json" to lang("a" to "For the site"))
        assertEquals(mapOf("two" to "2 0 0"), find().with())
        folder.put("kubejs/$page", "First\nSecond\nThird")
        assertEquals(mapOf("" to "3 3 0"), find().with("assets/one/patchouli_books/b/ko_kr/a.json" to "첫째"))
    }

    @Test
    fun `a page counts when it is translated, wherever it lies`() {
        mod("one", "assets/lang/en_us.json" to lang("a" to "A sword"))
        assertEquals(mapOf("lang" to "1 1 0"), find().with("assets/lang/ko_kr.json" to lang("a" to "검")))

        // Until 1.12 the game asks for it in small letters.
        val old = folder.resolve("old")
        old.put("mods/one.jar", zip("mcmod.info" to "[{\"modid\": \"one\"}]", "assets/one/doc/en_us/wlanCard.md" to "# A card"))
        val tally = Game(Loader.FORGE, "1.12.2", old, log).let { Tally.find(it, Places(it, "ko_kr"), "ko_kr", emptyMap(), kept) }
        assertEquals(mapOf("one" to "1 1 0"), tally.with("assets/one/doc/ko_kr/wlancard.md" to "# 카드"))
    }

    @Test
    fun `each part of a line of a quest that is put together is one`() {
        val parts = "[\"\",{\"text\":\"Dig \"},{\"text\":\"a hole\",\"clickEvent\":{\"value\":\"Not this\"}}]"
        folder.put(
            "config/ftbquests/quests/lang/en_us.snbt",
            "{ quest.1A.title: \"First day\", quest.1A.quest_subtitle: \"Hands\", quest.1A.quest_desc: [\"Get wood\", \"\", \"${parts.replace("\"", "\\\"")}\", \"{image:a:b.png}\"], chapter.2B.title: \"{a.key}\" }",
        )
        folder.put("config/ftbquests/quests/lang/ko_kr.snbt", "{ quest.1A.title: \"첫날\", quest.1A.quest_subtitle: \"손\", quest.1A.quest_desc: [\"Get wood\"] }")
        folder.put("config/ftbquests/quests/chapters/a.snbt", "{ id: \"2B\", quests: [{ id: \"1A\" }] }")
        assertEquals(mapOf("" to "5 1 2"), find().with(shown("Dig ")))
        assertEquals(mapOf("" to "5 3 2"), find().with(shown("Dig ", "a hole", "Get wood")))
    }

    @Test
    fun `the code of a mod counts with the mod`() {
        mod("one", "assets/one/lang/en_us.json" to lang("a" to "A sword"))
        val code = mapOf("one" to mapOf("moru.one.01" to "In code", "moru.one.02" to "In code too", "moru.one.04" to "%s/%s"), "two" to mapOf("moru.two.03" to "Nothing but this"))
        assertEquals(mapOf("one" to "3 1 0", "two" to "1 0 0"), find(code).with("assets/one/lang/ko_kr.json" to lang("moru.one.02" to "코드")))
    }

    @Test
    fun `a file of data counts once, from where the game takes it`() {
        fun step(name: String) = "data/one/advancements/$name.json"
        mod(
            "one", step("a") to "Old step", step("b") to "Gone step\nIt was longer", step("c") to "Third step", step("d") to "Fourth step",
            "1-20-5-overlay/${step("e")}" to "For another version", "assets/one/lang/en_us.json" to lang("a" to "A sword"),
        )
        mod("two", step("d") to "Fourth step")
        folder.put("datapacks/more.zip", zip(step("a") to "New step", step("b") to "{}", step("c") to "Nobody sees this"))
        folder.put("kubejs/${step("c")}", "Kube step\nand another")
        val tally = find()
        assertEquals(mapOf("" to "3 0 0", "one" to "2 0 0"), tally.with())
        assertEquals(mapOf("" to "3 2 0", "one" to "2 1 0"), tally.with(shown("New step", "Kube step", "Old step", "Fourth step")))
    }

    @Test
    fun `language files that only a mod reads count with it`() {
        val said = "You may not build here"
        mod(
            "one", "assets/one/lang/en_us.json" to lang("both" to "The player has this too"),
            "data/one/lang/en_us.json" to lang("both" to "The player has this too", "no" to said, "yes" to "You may build here", "ok" to "Fine", "_comment" to "For the server"),
            "data/one/lang/ko_kr.json" to lang("yes" to "여기에는 지어도 돼요"),
            "assets/one/one/journal_lang/en_us.json" to lang("title" to "Journal", "first" to "First day", "of" to "%s"),
            "assets/one/one/journal_lang/ko_kr.json" to lang("title" to "일지"),
        )
        folder.put("config/two/lang/en_us.json", lang("claim" to "Claim", "here" to "You are in a claim"))
        folder.put("config/two/lang/ko_kr.json", lang("claim" to "영역"))
        val tally = find()
        assertEquals(mapOf("one" to "5 0 2", "two" to "2 0 1"), tally.with())
        assertEquals(mapOf("one" to "5 1 2", "two" to "2 1 1"), tally.with(shown(said, "You are in a claim")))
        val ofMod = "assets/one/lang/ko_kr.json" to lang("moru.one.${SourceHash.hex(said)}" to "여기에는 지을 수 없어요")
        assertEquals(mapOf("one" to "5 2 2", "two" to "2 0 1"), tally.with(ofMod, "assets/one/one/journal_lang/ko_kr.json" to lang("title" to "일지", "first" to "첫날")))
        folder.put("config/two/lang/en_us.json", lang("claim" to "Claim"))
        assertNull(Tally.here(kept, Places(game, "ko_kr")))
    }

    @Test
    fun `it is kept until something else is installed`() {
        mod("one", "assets/one/lang/en_us.json" to lang("a" to "A sword"), "assets/one/patchouli_books/b/en_us/a.json" to "First", "data/one/loot/a.json" to "Second")
        folder.put("kubejs/client_scripts/a.js", "event.add('a:b', Text.of('x')); item.displayName('A long name')")
        val found = find(null)
        val again = assertNotNull(Tally.here(kept, Places(game, "ko_kr")))
        assertEquals(found.with(shown("Second")), again.with(shown("Second")))
        assertEquals(setOf(Purpose.CODE, Purpose.SCRIPTS), again.unknown)
        assertNull(Tally.here(kept, Places(game, "ja_jp")))
        mod("two", "assets/two/lang/en_us.json" to lang("a" to "A sword"))
        assertNull(Tally.here(kept, Places(game, "ko_kr")))
        folder.put("${About.ID}/lines.json.gz", ByteArray(100))
        assertNull(Tally.here(kept, Places(game, "ko_kr")))
    }

    @Test
    fun `another build of the same version counts again`() {
        mod("one", "assets/one/lang/en_us.json" to lang("a" to "A sword"))
        find()
        assertNotNull(Tally.here(kept, Places(game, "ko_kr")))
        val file = folder.resolve("${About.ID}/lines.json.gz")
        Files.write(file, gzip(unpack(Files.readAllBytes(file), 10_000).ofAnotherBuild()))
        assertNull(Tally.here(kept, Places(game, "ko_kr")))
    }

    @Test
    fun `without the library it says what it can't count`() {
        TestLines.isMissing = true
        mod("one", "assets/one/lang/en_us.json" to lang("a" to "A sword"))
        folder.put("kubejs/client_scripts/a.js", "event.create('a:b').texture('some/thing here')")
        assertEquals(setOf(Purpose.DATA), find().unknown)
        mod("two", "assets/two/patchouli_books/b/en_us/a.json" to "{}")
        folder.put("config/fancymenu/customization/title.txt", "Play now")
        val tally = find(null)
        assertEquals(setOf(Purpose.DATA, Purpose.BOOKS, Purpose.MENUS, Purpose.CODE), tally.unknown)
        assertEquals(mapOf("one" to "1 0 0"), tally.with())
    }
}
