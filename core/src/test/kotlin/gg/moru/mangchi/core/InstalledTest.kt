package gg.moru.mangchi.core

import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir

class InstalledTest {
    @TempDir
    lateinit var game: Path

    private val log = Said()

    private fun places(version: String = "1.20.1", language: String = "ko_kr") = Places(Game(Loader.FORGE, version, game, log), language)

    private fun lang(vararg lines: Pair<String, String>) =
        StringBuilder().also { Json.write(mapOf(*lines), it) }.toString()

    @Test
    fun `reads mods and the jars in them`() {
        val library = zip(
            "assets/ponder/lang/en_us.json" to lang("ponder" to "Ponder"),
            "META-INF/jars/deeper.jar" to zip("assets/deeper/lang/en_us.json" to lang("no" to "No")),
        )
        game.put(
            "mods/create.jar",
            zip(
                "META-INF/mods.toml" to "[[mods]]\nmodId=\"create\" # ours\n[[dependencies.create]]\nmodId = \"forge\"\n",
                "assets/create/lang/en_us.json" to "{ \"shaft\": \"Shaft\" // turns\n }",
                "assets/create/lang/ko_kr.json" to lang("shaft" to "축"),
                "assets/create/lang/ja_jp.json" to lang("shaft" to "シャフト"),
                "assets/create/patchouli_books/guide/en_us/entries/start.json" to "{}",
                "META-INF/jarjar/ponder.jar" to library,
            ),
        )
        game.put("mods/code.jar", zip("fabric.mod.json" to "{\"id\": \"code-only\"}"))
        game.put("mods/off.jar.disabled", zip("assets/off/lang/en_us.json" to lang("off" to "Off")))

        val installed = places().read()
        assertEquals(setOf("create", "ponder", "code-only"), installed.namespaces)
        assertEquals<Map<*, *>>(
            mapOf("create" to mapOf("shaft" to "Shaft"), "ponder" to mapOf("ponder" to "Ponder")),
            installed.english,
        )
        assertEquals<Map<*, *>>(mapOf("create" to mapOf("shaft" to "축")), installed.own)
        assertEquals(setOf("create/patchouli_books/guide/en_us/entries/start.json"), installed.pages)
        assertEquals(emptyList(), log.lines)
    }

    @Test
    fun `what a modpack says goes over what a mod says`() {
        game.put("mods/a.jar", zip("assets/a/lang/en_us.json" to lang("one" to "One", "two" to "Two")))
        game.put("kubejs/assets/a/lang/en_us.json", lang("one" to "The First"))
        game.put("config/openloader/resources/pack.zip", zip("assets/a/lang/en_us.json" to lang("two" to "The Second")))
        game.put("config/openloader/resources/folder/assets/b/lang/ko_kr.json", lang("three" to "셋"))
        game.put("packmenu/resources/assets/packmenu/lang/en_us.json", lang("packmenu.wiki" to "Wiki"))
        val installed = places().read()
        assertEquals<Map<*, *>?>(mapOf("one" to "The First", "two" to "The Second"), installed.english["a"])
        assertEquals<Map<*, *>?>(mapOf("three" to "셋"), installed.own["b"])
        assertEquals<Map<*, *>?>(mapOf("packmenu.wiki" to "Wiki"), installed.english["packmenu"])
    }

    @Test
    fun `reads what mods had until 1_12`() {
        val about = "[{\n\"modid\": \"energy\", \"name\": \"§bEnergy\nControl\", \"logoFile\": \"/logo.png\"}]"
        game.put(
            "mods/a.jar",
            zip(
                "mcmod.info" to about,
                "assets/energy/lang/en_US.lang" to "# ours\r\ntile.cell.name=Cell\ntip.left=Left: \ntip.of=%d of %d=all\n",
                "assets/energy/lang/en_us.json" to lang("new" to "New"),
                "assets/energy/lang/ko_kr.lang" to "tile.cell.name=전지\n",
            ),
        )
        game.put("mods/1.12.2/b.zip", zip("mcmod.info" to "{\"modListVersion\": 2, \"modList\": [{\"modid\": \"AS_Other\"}]}"))
        game.put("mods/1.7.10/c.jar", zip("assets/older/lang/en_us.lang" to "a=A"))
        game.put("resources/energy/lang/en_us.lang", "tile.cell.name=Battery\n")

        val places = places("1.12.2")
        val installed = places.read()
        assertEquals(setOf("energy", "as_other"), installed.namespaces)
        assertEquals<Map<*, *>>(
            mapOf("energy" to mapOf("tile.cell.name" to "Battery", "tip.left" to "Left:", "tip.of" to "%d of %d=all")), installed.english,
        )
        assertEquals<Map<*, *>>(mapOf("energy" to mapOf("tile.cell.name" to "전지")), installed.own)
        assertEquals(listOf("energy" to "Energy\nControl", "AS_Other" to "AS_Other"), installed.mods.map { it.id to it.name })
        assertEquals("/logo.png".drop(1), installed.mods.first().logo)
        assertEquals(listOf(game.resolve("resources/energy/lang/ko_kr.lang")), places.languageFiles())
        val translation = Texts(mapOf("tip.left" to listOf(Row("남음:", SourceHash.hex("Left:"), false))), emptyMap())
        assertEquals(mapOf("tip.left" to "남음: "), Join(installed, "ko_kr").lang("energy", listOf(translation)))
        assertEquals(emptyMap(), places().read().english - "energy")
    }

    @Test
    fun `a book in the game folder is one of Patchouli's`() {
        game.put("patchouli_books/guide/book.json", "{}")
        game.put("patchouli_books/guide/en_us/entries/first/start.json", "{\"name\":\"Start\"}")
        game.put("patchouli_books/guide/en_us/entries/own.json", "{}")
        game.put("patchouli_books/guide/ko_kr/entries/own.json", "{}")
        val pages = listOf("first/start", "own", "no_such").associate { "patchouli_books/guide/ko_kr/entries/$it.json" to "{\"name\":\"시작\"}" }
        assertEquals(
            mapOf("patchouli/patchouli_books/guide/ko_kr/entries/first/start.json" to "{\"name\":\"시작\"}"),
            Join(places().read(), "ko_kr").pages("patchouli", listOf(Texts(emptyMap(), pages))),
        )
    }

    @Test
    fun `an old book is with a mod's data, and its templates stay as they are`() {
        game.put(
            "mods/a.jar",
            zip(
                "data/a/patchouli_books/guide/en_us/entries/start.json" to "{\"text\":\"The start\"}",
                "data/a/patchouli_books/guide/en_us/templates/two.json" to "{\"text\":\"#title\"}",
                "data/a/recipes/en_us/two.json" to "{}",
            ),
        )
        val pages = listOf("entries/start", "templates/two").associate { "patchouli_books/guide/ko_kr/$it.json" to "{\"text\":\"#제목\"}" }
        assertEquals(
            mapOf("a/patchouli_books/guide/ko_kr/entries/start.json" to "{\"text\":\"#제목\"}"),
            Join(places().read(), "ko_kr").pages("a", listOf(Texts(emptyMap(), pages))),
        )
        assertEquals(2, places().read().pages.size)
        assertEquals(setOf("a/patchouli_books/guide/en_us/entries/start.json"), places().read().originals.keys)
    }

    @Test
    fun `a guide can be in a folder of any name`() {
        game.put(
            "mods/a.jar",
            zip(
                "assets/a/a_guide/index.md" to "# Start",
                "assets/a/a_guide/own.md" to "# Own",
                "assets/a/a_guide/_ko_kr/own.md" to "# 모드가 옮긴 것",
                "assets/a/a_guide/late/end.md" to "# End",
            ),
        )
        game.put("kubejs/assets/a/a_guide/_ko_kr/late/end.md", "# 모드팩이 옮긴 것")
        game.put("kubejs/assets/a/a_guide/added.md", "# Added")
        val pages = listOf("index", "own", "late/end", "added", "no_such").associate { "a_guide/_ko_kr/$it.md" to "# 번역" }
        assertEquals(
            mapOf("a/a_guide/_ko_kr/index.md" to "# 번역", "a/a_guide/_ko_kr/added.md" to "# 번역"),
            Join(places().read(), "ko_kr").pages("a", listOf(Texts(emptyMap(), pages))),
        )
    }

    @Test
    fun `a broken jar or file is passed over`() {
        game.put("mods/broken.jar", "no zip at all")
        game.put(
            "mods/half.jar",
            zip(
                "assets/half/lang/en_us.json" to "[".repeat(100_000),
                "assets/half/lang/ko_kr.json" to lang("a" to "가"),
                "META-INF/jars/broken.jar" to "no zip either",
            ),
        )
        game.put("mods/huge.jar", zip("META-INF/jars/in.jar" to zip("assets/huge/lang/en_us.json" to ByteArray(20_000_000))))
        val installed = places().read()
        assertEquals<Map<*, *>>(mapOf("half" to mapOf("a" to "가")), installed.own)
        assertEquals(listOf("broken.jar", "huge.jar"), log.lines.map { it.substringAfter("mods${File.separator}").substringBefore(":") }.sorted())
    }

    @Test
    fun `what a broken file says fills only what no whole one does`() {
        fun broken(vararg lines: String) = lines.joinToString("\n", "{\n", "\n}")
        game.put("mods/b.jar", zip("assets/b/lang/en_us.json" to lang("one" to "One", "two" to "Two"), "assets/b/lang/ko_kr.json" to lang("one" to "하나")))
        // One is read before the mod's own file and one after it.
        game.put("mods/a.jar", zip("assets/b/lang/ko_kr.json" to broken("\"one\": \"첫째\"", "\"two\": \"둘째\"")))
        game.put("mods/c.jar", zip("assets/b/lang/ko_kr.json" to broken("\"one\": \"일\"", "\"three\": \"삼\"")))
        val installed = places().read()
        assertEquals<Map<*, *>?>(mapOf("one" to "하나", "two" to "둘째", "three" to "삼"), installed.own["b"])
        assertEquals(setOf("b"), installed.broken)
    }

    @Test
    fun `a link to nowhere and a folder nobody may read are nothing`() {
        game.put("mods/a.jar", zip("assets/a/lang/en_us.json" to lang("a" to "A")))
        game.put("kubejs/assets/a/lang/ko_kr.json", lang("a" to "가"))
        game.put("kubejs/assets/closed/lang/ko_kr.json", lang("a" to "가"))
        try {
            Files.createSymbolicLink(game.resolve("mods/gone.jar"), game.resolve("nowhere.jar"))
        } catch (windows: java.io.IOException) {
            assumeTrue(false, "no links here")
        }
        val closed = game.resolve("kubejs/assets/closed").toFile()
        assumeTrue(closed.setReadable(false) && !Files.isReadable(closed.toPath()))
        try {
            assertEquals(places().signature, places().signature)
            val installed = places().read()
            assertEquals<Map<*, *>?>(mapOf("a" to "A"), installed.english["a"])
            assertEquals<Map<*, *>?>(mapOf("a" to "가"), installed.own["a"])
        } finally {
            closed.setReadable(true)
        }
    }

    @Test
    fun `tells when something has changed`() {
        assertEquals(places().signature, places().signature)
        val signatures = mutableListOf(places().signature)
        fun change(what: () -> Unit) {
            what()
            signatures += places().signature
        }
        change { game.put("mods/a.jar", zip("a" to "a")) }
        change { Files.setLastModifiedTime(game.resolve("mods/a.jar"), java.nio.file.attribute.FileTime.fromMillis(1_000)) }
        change { game.put("kubejs/assets/a/lang/en_us.json", lang("a" to "A")) }
        change { game.put("config/ftbquests/quests/chapters/one.snbt", "{ }") }
        change { game.put("patchouli_books/guide/en_us/entries/one.json", "{}") }
        change { Files.delete(game.resolve("mods/a.jar")) }
        assertEquals(signatures.size, signatures.toSet().size)
        assertNotEquals(places().signature, places(language = "ja_jp").signature)
    }

    @Test
    fun `a new name by a modpack ends the old one in the player's language`() {
        game.put(
            "mods/a.jar",
            zip(
                "assets/a/lang/en_us.json" to lang("one" to "Steel Ingot", "two" to "Zinc Ore", "three" to "Old Gear", "four" to "Plate"),
                "assets/a/lang/ko_kr.json" to lang("one" to "강철 주괴", "two" to "아연 광석", "three" to "낡은 톱니바퀴", "four" to "판"),
            ),
        )
        game.put("kubejs/assets/a/lang/en_us.json", lang("one" to "Star Steel", "two" to "Zinc ore", "three" to "New Gear", "four" to "Sheet"))
        game.put("kubejs/assets/a/lang/ko_kr.json", lang("four" to "얇은 판"))
        val join = Join(places().read(), "ko_kr")
        val ours = Texts(mapOf("one" to listOf(Row("별의 강철", SourceHash.hex("Star Steel"), false)), "two" to listOf(Row("아연", null, false))), emptyMap())
        val lines = join.lang("a", listOf(ours))
        assertEquals(mapOf("one" to "별의 강철", "three" to "New Gear"), lines)
        assertEquals(1 to 2, join.part("a", lines, null).let { it.ours to it.own })
    }

    @Test
    fun `resource packs count when they are switched on`() {
        game.put("mods/a.jar", zip("assets/a/lang/en_us.json" to lang("one" to "One")))
        for (name in listOf("On's", "Off")) {
            game.put(
                "resourcepacks/$name.zip",
                zip(
                    "assets/trainers/lang/en_us.json" to lang(name to "Brock"),
                    "assets/minecraft/lang/en_us.json" to lang("block.minecraft.stone" to "Stone"),
                    "assets/not_here/textures/item/a.png" to "",
                ),
            )
        }
        game.put("resourcepacks/Folder/assets/a/lang/en_us.json", lang("one" to "The One"))
        game.put("config/defaultoptions/options.txt", "lang:en_us\nresourcePacks:[\"vanilla\",\"file/On\\u0027s.zip\",\"file/Folder\",\"file/../../Off\"]\n")
        val installed = places().read()
        assertEquals<Map<*, *>>(mapOf("a" to mapOf("one" to "The One"), "trainers" to mapOf("On's" to "Brock")), installed.english)
        assertEquals(setOf("a", "trainers"), installed.namespaces)

        val before = places().signature
        game.put("options.txt", "resourcePacks:[\"vanilla\",\"file/Off.zip\"]\n")
        assertNotEquals(before, places().signature)
        assertEquals<Map<*, *>>(mapOf("a" to mapOf("one" to "One"), "trainers" to mapOf("Off" to "Brock")), places().read().english)
    }

    @Test
    fun `lines made of colored parts stay whole`() {
        val english = """{"a.on": ["", {"text": "[", "color": "gray"}, {"text": "Shown", "color": "gray"}, " now"], "a.plain": "Plain"}"""
        game.put("mods/a.jar", zip("assets/a/lang/en_us.json" to english, "assets/a/lang/ko_kr.json" to """{"a.on": ["", " ", {"text": "보임"}, " 지금"]}"""))
        game.put("mods/b.jar", zip("assets/b/lang/en_us.json" to """{"b.tab": {"text": "Tab", "color": "aqua", "extra": ["!"]}, "b.other": [{"text": "Other"}]}"""))
        val installed = places().read()
        val ours = Texts(mapOf("b.tab.text" to listOf(Row("탭", SourceHash.hex("Tab"), false)), "b.tab.color" to listOf(Row("청록", null, false))), emptyMap())
        val lines = Join(installed, "ko_kr").lang("b", listOf(ours))
        val file = Rich.file(lines, installed.rich["b"].orEmpty(), emptyMap())
        assertEquals<Map<*, *>>(mapOf("b.tab" to mapOf("text" to "탭", "color" to "aqua", "extra" to listOf("!"))), file)
        val pack = Pack.Builder().also { it.add("ko_kr.json", file) }.build()
        assertEquals(mapOf("b.tab.text" to "탭", "b.tab.extra[0]" to "!"), pack.lines("ko_kr.json"))
        assertEquals("보임", installed.own["a"]!!["a.on[2].text"])
        assertEquals<Map<*, *>>(
            mapOf("a.on" to listOf("", mapOf("text" to " ", "color" to "gray"), mapOf("text" to "나옴", "color" to "gray"), " 지금")),
            Rich.file(mapOf("a.on[2].text" to "나옴"), installed.rich["a"].orEmpty(), installed.own["a"].orEmpty() + ("a.on[1].text" to " ")),
        )
    }

    @Test
    fun `packs inside of a mod only add what nobody else says`() {
        game.put(
            "mods/a.jar",
            zip(
                "assets/a/lang/en_us.json" to lang("one" to "One"),
                "packs/tooltips/assets/a/lang/en_us.json" to lang("one" to "Another One", "tip" to "Hits twice", "tip.2" to "Burns"),
                "packs/tooltips/assets/a/lang/ko_kr.json" to lang("one" to "다른 하나", "tip.2" to "불타요"),
                "packs/tooltips/assets/not_here/lang/en_us.json" to lang("two" to "Two"),
                "packs/tooltips/assets/minecraft/lang/en_us.json" to lang("menu.quit" to "Leave"),
            ),
        )
        val installed = places().read()
        assertEquals<Map<*, *>>(mapOf("a" to mapOf("one" to "One", "tip" to "Hits twice", "tip.2" to "Burns")), installed.english)
        assertEquals<Map<*, *>>(mapOf("a" to mapOf("tip.2" to "불타요")), installed.own)
        assertEquals(setOf("a"), installed.namespaces)
    }
}
