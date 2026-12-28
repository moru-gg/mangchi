package gg.moru.mangchi.core

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.file.Path
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir

/** Files as FTB Quests writes them, and as people leave them. */
class QuestsTest {
    @TempDir
    lateinit var game: Path

    private fun put(path: String, text: String) = game.put("config/ftbquests/quests/$path", text)

    private fun row(text: String, source: String? = null) = listOf(Row(text, source?.let(SourceHash::hex), false))

    private fun byHash(vararg rows: Pair<String, List<Row>>) = Quests(game).byHash(mapOf(*rows))

    private fun hashes(vararg texts: Pair<String, String>) = texts.associate { (english, text) -> SourceHash.hex(english) to text }

    @Test
    fun `reads chapters that have their text in them`() {
        put(
            "chapters/beginnings.snbt",
            """
            {
            	default_hide_dependency_lines: false
            	filename: "beginnings"
            	group: "1E3C4B5FFAE48A39"
            	icon: {
            		Count: 1
            		id: "minecraft:oak_log"
            		tag: { display: { Name: '{"text":"A Log"}' }, history: [L; 3L, -4L] }
            	}
            	id: "0A1B2C3D4E5F6071"
            	images: [{ height: 1.0d, hover: ["Look here"], image: "ftbquests:item/book" }]
            	order_index: 0
            	quest_links: [{ id: "4444444444444444", linked_quest: "1111111111111111", title: "Back" }]
            	quests: [
            		{
            			description: [
            				"Punch a &2tree&r."
            				""
            				"Say \"please\" \\& wait.\nTwice."
            				"{@pagebreak}"
            				"{image:ftbquests:textures/tree.png width:100 height:50 align:center}"
            				"{ftbquests.chapter.beginnings.quest1111111111111111.description3}"
            				"[\"\", { \"text\": \"The wiki\", \"clickEvent\": { \"action\": \"open_url\", \"value\": \"https://example.com\" } }]"
            			]
            			id: "1111111111111111"
            			rewards: [{ count: 16, id: "3333333333333333", item: "minecraft:apple", title: "Apples", type: "item" }]
            			subtitle: "One foot"
            			tasks: [
            				{ id: "2222222222222220", item: "minecraft:oak_log", type: "item" }
            				{ id: "2222222222222222", title: "Wood", type: "checkmark", optional_task: true }
            			]
            			title: "First Steps"
            			x: -1.5d
            			y: 0.0d
            		}
            		{ id: "5555555555555555", tasks: [ ], title: "{ftbquests.chapter.beginnings.quest5555555555555555.title}" }
            	]
            	subtitle: ["Where it", "begins"]
            	title: "Beginnings"
            }
            """.trimIndent(),
        )
        put("chapter_groups.snbt", "{\n\tchapter_groups: [\n\t\t{ id: \"1E3C4B5FFAE48A39\", title: \"Act I\" }\n\t]\n}")
        put("data.snbt", "{\n\tdefault_reward_team: false\n\ttitle: \"&dThe Book&r\"\n\tversion: 13\n}")
        put("reward_tables/loot.snbt", "{\n\tid: \"7777777777777777\"\n\trewards: [\n\t\t{ item: \"minecraft:bow\", title: \"A Bow\" }\n\t]\n\ttitle: \"Loot\"\n}")

        val quests = Quests(game)
        assertEquals(setOf("0A1B2C3D4E5F6071", "1111111111111111", "5555555555555555"), quests.ids)
        assertEquals<Map<*, *>>(
            mapOf(
                "file.0000000000000001.title" to "&dThe Book&r",
                "chapter_group.1E3C4B5FFAE48A39.title" to "Act I",
                "chapter.0A1B2C3D4E5F6071.title" to "Beginnings",
                "chapter.0A1B2C3D4E5F6071.chapter_subtitle.0" to "Where it",
                "chapter.0A1B2C3D4E5F6071.chapter_subtitle.1" to "begins",
                "quest.1111111111111111.title" to "First Steps",
                "quest.1111111111111111.quest_subtitle" to "One foot",
                "quest.1111111111111111.quest_desc.0" to "Punch a &2tree&r.",
                "quest.1111111111111111.quest_desc.2" to "Say \"please\" \\& wait.\nTwice.",
                "quest.1111111111111111.quest_desc.6" to
                    "[\"\", { \"text\": \"The wiki\", \"clickEvent\": { \"action\": \"open_url\", \"value\": \"https://example.com\" } }]",
                "task.2222222222222222.title" to "Wood",
                "reward.3333333333333333.title" to "Apples",
                "quest_link.4444444444444444.title" to "Back",
                "reward_table.7777777777777777.title" to "Loot",
            ),
            quests.english.filterKeys { !it.startsWith("#") },
        )
        val loose = quests.english.filterKeys { it.startsWith("#") }.values.toSet()
        assertEquals(setOf("{\"text\":\"A Log\"}", "Look here", "A Bow"), loose, "no translation has a key for these")
    }

    @Test
    fun `reads files of a language, in one piece and in many`() {
        put("chapters/start.snbt", "{\n\tid: \"0A1B2C3D4E5F6071\"\n\tquests: [\n\t\t{ id: \"1111111111111111\" }\n\t]\n}")
        put("lang/en_us.snbt", "{\n\tquest.1111111111111111.quest_desc: [\"One\", \"\", \"Two\"]\n\tquest.1111111111111111.title: \"Named\"\n}")
        put("lang/en_us/chapter.snbt", "{\n\tchapter.0A1B2C3D4E5F6071.title: \"Start\"\n}")
        put("lang/en_us/chapters/start.snbt", "{\n\ttask.2222222222222222.title: \"Wood\"\n}")
        put("lang/ko_kr/chapter.snbt", "{\n\tchapter.0A1B2C3D4E5F6071.title: \"시작\"\n}")
        val quests = Quests(game)
        assertEquals(setOf("0A1B2C3D4E5F6071", "1111111111111111"), quests.ids)
        assertEquals<Map<*, *>>(
            mapOf(
                "quest.1111111111111111.quest_desc.0" to "One",
                "quest.1111111111111111.quest_desc.2" to "Two",
                "quest.1111111111111111.title" to "Named",
                "chapter.0A1B2C3D4E5F6071.title" to "Start",
                "task.2222222222222222.title" to "Wood",
            ),
            quests.english,
        )
    }

    @Test
    fun `is known by chapters that only their texts are left of`() {
        put("chapters/beginnings.snbt", "{\n\tid: \"0A1B2C3D4E5F6071\"\n\tquests: [{ id: \"1111111111111111\" }]\n}")
        put("lang/en_us/chapter.snbt", "{\n\tchapter.0A1B2C3D4E5F6071.title: \"Beginnings\"\n\tchapter.6666666666666666.title: \"The End\"\n}")
        put("lang/en_us/chapters/end.snbt", "{\n\tquest.7777777777777777.title: \"The Egg\"\n\ttask.8888888888888888.title: \"Get it\"\n}")
        assertEquals(setOf("0A1B2C3D4E5F6071", "1111111111111111", "6666666666666666", "7777777777777777"), Quests(game).ids)
    }

    @Test
    fun `reads JSON5, and then nothing that is left from before it`() {
        put("data.json5", "{\n  version: 13,\n  fallback_locale: \"en_us\",\n}\n")
        put("data.snbt", "{\n\ttitle: \"An old name\"\n}")
        put("chapters/start.json5", "{\n  id: \"0A1B2C3D4E5F6071\",\n  quests: [\n    { id: \"1111111111111111\", x: -1.5, },\n  ],\n}\n")
        put("lang/en_us/chapters/start.json5", "{\n  \"quest.1111111111111111.quest_desc\": [\n    \"One \\\\& \\u00a7ltwo\",\n    \"\",\n  ],\n}\n")
        val quests = Quests(game)
        assertEquals(setOf("0A1B2C3D4E5F6071", "1111111111111111"), quests.ids)
        assertEquals<Map<*, *>>(mapOf("quest.1111111111111111.quest_desc.0" to "One \\& \u00A7ltwo"), quests.english)
    }

    @Test
    fun `a modpack may be written in another language than English`() {
        put("data.snbt", "{\n\tfallback_locale: \"zh_cn\"\n}")
        put("lang/en_us.snbt", "{\n\tquest.1111111111111111.title: \"Beginning\"\n}")
        put("lang/zh_cn.snbt", "{\n\tquest.1111111111111111.title: \"开始\"\n}")
        assertEquals<Map<*, *>>(mapOf("quest.1111111111111111.title" to "开始"), Quests(game).english)
    }

    @Test
    fun `reads what people write by hand`() {
        put(
            "chapters/hand.snbt",
            "# The first one\n{ id = '0A1B2C3D4E5F6071', title: Start, // no comment of FTB's\n  \t# nor text: \"}\"\n subtitle: ['It\\'s \\&here', 5, \"C#\"] }\n}",
        )
        // An escape it does not know is lost there with all it says.
        assertEquals<Map<*, *>>(emptyMap<String, String>(), Quests(game).english)
        put(
            "chapters/hand.snbt",
            "# The first one\n{ id = '0A1B2C3D4E5F6071', title: Start,\n  \t# nor text: \"}\"\n subtitle: ['It\\'s \\&here', \"In C#\"] }\n",
        )
        assertEquals<Map<*, *>>(
            mapOf(
                "chapter.0A1B2C3D4E5F6071.title" to "Start",
                "chapter.0A1B2C3D4E5F6071.chapter_subtitle.0" to "Its here",
                "chapter.0A1B2C3D4E5F6071.chapter_subtitle.1" to "In C#",
            ),
            Quests(game).english,
        )
    }

    @Test
    fun `a broken file takes no other with it`() {
        val whole = "{ id: \"0A1B2C3D4E5F6071\", title: \"Start\", quests: [{ id: \"1111111111111111\", title: \"Steps\" }] }"
        for (length in whole.indices) put("chapters/cut$length.snbt", whole.take(length))
        put("chapters/deep.snbt", "{ id: \"0A1B2C3D4E5F6071\", title: ${"[".repeat(100_000)}")
        put("chapters/list.snbt", "[\"Start\"]")
        put("chapters/line.snbt", "{ id: \"0A1B2C3D4E5F6071\", title: \"Two\nlines\" }")
        put("chapters/whole.snbt", "{ id: \"2222222222222222\", title: \"Whole\" }")
        assertEquals<Map<*, *>>(mapOf("chapter.2222222222222222.title" to "Whole"), Quests(game).english)
        assertEquals(setOf("2222222222222222"), Quests(game).ids)
    }

    @Test
    fun `a translation that says what it is for needs no such line here`() {
        put("chapters/start.snbt", "{ id: \"0A1B2C3D4E5F6071\", title: \"Start\" }")
        assertEquals(
            hashes("Begin" to "시작", "Start" to "출발", "Another" to "다른 것"),
            byHash(
                "chapter.0A1B2C3D4E5F6071.title" to row("시작", "Begin") + row("출발", "Start") + row("모름"),
                "quest.1111111111111111.title" to row("다른 것", "Another"),
            ),
        )
    }

    @Test
    fun `one that does not is for the line with its key`() {
        put(
            "chapters/start.snbt",
            "{ id: \"0A1B2C3D4E5F6071\", title: \"Start\", quests: [{ id: \"1111111111111111\"\n" +
                "title: \"{some.key}\", description: [\"One\", \"\", \"{@pagebreak}\", \"Two\", \"3\"] }] }",
        )
        assertEquals(
            hashes("Start" to "시작", "One" to "하나", "Two" to "둘"),
            byHash(
                "chapter.0A1B2C3D4E5F6071.title" to row("시작"),
                // The key was put in after it was translated.
                "quest.1111111111111111.title" to row("옛 제목"),
                "quest.1111111111111111.quest_desc.0" to row("하나"),
                "quest.1111111111111111.quest_desc.3" to row("둘"),
                "quest.2222222222222222.title" to row("없는 것"),
                "" to row("아무것도"),
            ),
        )
    }

    @Test
    fun `what somebody has added where nothing stands is no translation of nothing`() {
        put(
            "chapters/start.snbt",
            "{ id: \"0A1B2C3D4E5F6071\", quests: [{ id: \"1111111111111111\", description: [\"\"] }, { id: \"2222222222222222\", description: [\" \", \"\"] }] }",
        )
        assertEquals(emptyMap(), byHash("quest.1111111111111111.quest_desc.0" to row("방패예요"), "quest.2222222222222222.quest_desc.3" to row("검이에요")))
    }

    @Test
    fun `with paragraphs at other places than here, no line is that of another`() {
        put("chapters/start.snbt", "{ id: \"0A1B2C3D4E5F6071\", quests: [{ id: \"1111111111111111\", description: [\"One\", \"\", \"Two\"] }] }")
        val first = "quest.1111111111111111.quest_desc.0" to row("하나")
        val second = "quest.1111111111111111.quest_desc.2" to row("둘")
        val third = "quest.1111111111111111.quest_desc.4"
        assertEquals(hashes("One" to "하나", "Two" to "둘"), byHash(first, second))
        assertEquals(hashes("One\n\nTwo" to "하나"), byHash(first))
        assertEquals(hashes("One\n\nTwo" to "하나\n\n둘\n\n셋"), byHash(first, second, third to row("셋")))
        // What says what it is for does not matter to the others.
        assertEquals(hashes("One" to "하나", "Two" to "둘", "Three" to "셋"), byHash(first, second, third to row("셋", "Three")))
    }

    @Test
    fun `whoever translates by hand makes paragraphs of their own`() {
        fun quest(vararg lines: String) = put(
            "chapters/start.snbt",
            "{ id: \"0A1B2C3D4E5F6071\", quests: [{ id: \"1111111111111111\", description: [${lines.joinToString { "'$it'" }}] }] }",
        )
        val list = "quest.1111111111111111.quest_desc"
        val byHand = arrayOf("$list.0" to row("&7상자 16개를 채우세요."), "$list.2" to row("그리고 자요."), "$list.3" to row("&e푹이요."))
        val whole = "&7상자 16개를 채우세요.\n\n그리고 자요.\n&e푹이요."
        quest("&7Fill 16 crates, then sleep well.")
        assertEquals(hashes("&7Fill 16 crates, then sleep well." to whole), byHash(*byHand))
        quest("Fill 16 crates.", "", "Then sleep.", "", "Well.")
        assertEquals(hashes("Fill 16 crates.\n\nThen sleep.\n\nWell." to whole), byHash(*byHand))

        // It says something else by now, or nobody can tell where in it the new page begins.
        quest("Fill 32 crates, then sleep well.")
        assertEquals(emptyMap(), byHash(*byHand))
        quest("Fill 16 crates.", "{@pagebreak}", "Then sleep well.")
        assertEquals(emptyMap(), byHash(*byHand))
        quest("Fill 16 crates, then sleep well.")
        assertEquals(emptyMap(), byHash(*byHand, "$list.99999999999" to row("끝")))
        assertEquals(emptyMap(), byHash(*byHand, "$list.99999" to row("끝")))
    }

    /**
     * What a data pack says to a player. An advancement is one by itself, an item may have been called so by anybody, and a
     * sign may be anybody's unless it is known by two of its lines.
     */
    @Test
    fun `one word is known by itself where somebody says so`() {
        val shown = hashes("Excalibur" to "엑스칼리버", "Prestige" to "프레스티지", "Shop" to "상점").mapKeys { (hash, _) -> hash }
        val hash = { text: String -> SourceHash.hex(text) }
        val texts = ModpackTexts.read(
            "{\"shown\":{${shown.entries.joinToString(",") { (hash, text) -> "\"$hash\":\"$text\"" }}}," +
                "\"words\":{\"advancement\":[\"${hash("Prestige")}\"],\"item\":[\"${hash("Shop")}\"],\"said\":[\"${hash("Excalibur")}\",\"${hash("Not here")}\"]," +
                "\"sign\":[\"${hash("Shop\nof Ann")}\"]}}",
        )
        assertEquals(
            shown.mapKeys { (hash, _) -> "moru.shown.$hash" } + ("moru.word.${hash("Excalibur")}" to "엑스칼리버") +
                ("moru.sign.${hash("Shop\nof Ann")}" to ""),
            Join(Installed(), "ko_kr").shown(listOf(texts), Quests(game), ModpackFiles(game)),
        )
    }

    @Test
    fun `a description is all from one translation of the modpack`() {
        put("chapters/start.snbt", "{ id: \"0A1B2C3D4E5F6071\", title: \"Start\", quests: [{ id: \"1111111111111111\", description: [\"Punch\", \"a tree\"] }] }")
        fun modpack(vararg rows: Pair<String, List<Row>>, shown: Map<String, String> = emptyMap()) = ModpackTexts(emptyMap(), mapOf(*rows), shown)
        val first = "quest.1111111111111111.quest_desc.0"
        val second = "quest.1111111111111111.quest_desc.1"
        val title = "chapter.0A1B2C3D4E5F6071.title"
        val better = modpack(first to row("나무를 치세요"), title to row("시작"), shown = hashes("A script's" to "스크립트의"))
        val other = modpack(first to row("치세요,"), second to row("나무를"), title to row("출발"), shown = hashes("A script's" to "다른"))
        assertEquals(
            hashes(
                "Punch\na tree" to "나무를 치세요", "Punch" to "치세요,", "a tree" to "나무를", "Start" to "시작", "A script's" to "스크립트의",
            ).mapKeys { (hash, _) -> "moru.shown.$hash" },
            Join(Installed(), "ko_kr").shown(listOf(better, other), Quests(game), ModpackFiles(game)),
        )
    }

    @Test
    fun `a sentence over several lines is each line's part of it`() {
        put("chapters/start.snbt", "{ id: \"0A1B2C3D4E5F6071\", quests: [{ id: \"1111111111111111\", description: [\"Go up,\", \"then down\", \"\", \"Twice.\\nNow.\"] }] }")
        val list = "quest.1111111111111111.quest_desc"
        val sentence = row("올라갔다가\n내려가요", "Go up,\nthen down")
        assertEquals(
            hashes("Go up,\nthen down" to "올라갔다가\n내려가요", "Go up," to "올라갔다가", "then down" to "내려가요", "Twice.\nNow." to "두 번.\n지금."),
            byHash("$list.0" to sentence + row("올라가요"), "$list.1" to row("내려가요"), "$list.3" to row("두 번.\n지금.", "Twice.\nNow.")),
        )
        // The same at another place, or with a line more than here, is not what stands here.
        assertEquals(hashes("Go up,\nthen down" to "올라갔다가\n내려가요"), byHash("$list.1" to sentence))
        assertEquals(hashes("Go up,\nthen down\nagain" to "하나\n둘\n셋"), byHash("$list.0" to row("하나\n둘\n셋", "Go up,\nthen down\nagain")))
    }

    @Test
    fun `JSON lines are translated piece by piece`() {
        val line = "[\"See \", {\"text\":\"the wiki\",\"clickEvent\":{\"action\":\"open_url\",\"value\":\"https://example.com/new\"}}]"
        put("chapters/start.snbt", "{ id: \"0A1B2C3D4E5F6071\", title: '$line' }")
        val old = "[\"이것을 보세요: \", {\"text\":\"위키\",\"clickEvent\":{\"action\":\"open_url\",\"value\":\"https://example.com/old\"}}]"
        assertEquals(hashes("See " to "이것을 보세요: ", "the wiki" to "위키"), byHash("chapter.0A1B2C3D4E5F6071.title" to row(old)))
        assertEquals(emptyMap(), byHash("chapter.0A1B2C3D4E5F6071.title" to row("[\"이것을 보세요\"]")))
    }

    /** A table with texts, whole numbers and lists, as the game writes it. */
    private fun nbt(table: Map<String, Any>): ByteArray {
        val bytes = ByteArrayOutputStream()
        val out = DataOutputStream(bytes)
        fun kind(value: Any?) = when (value) {
            is String -> 8
            is Int -> 3
            is Double -> 6
            is List<*> -> 9
            else -> 10
        }
        fun write(value: Any?) {
            when (value) {
                is String -> out.writeUTF(value)
                is Int -> out.writeInt(value)
                is Double -> out.writeDouble(value)
                is List<*> -> {
                    out.writeByte(if (value.isEmpty()) 0 else kind(value[0]))
                    out.writeInt(value.size)
                    value.forEach(::write)
                }
                is Map<*, *> -> {
                    for ((name, inner) in value) {
                        out.writeByte(kind(inner))
                        out.writeUTF(name as String)
                        write(inner)
                    }
                    out.writeByte(0)
                }
            }
        }
        out.writeByte(10)
        out.writeUTF("")
        write(table)
        return ByteArrayOutputStream().also { packed -> GZIPOutputStream(packed).use { it.write(bytes.toByteArray()) } }.toByteArray()
    }

    @Test
    fun `until 1_12 each quest is a file by its id`() {
        val book = "config/ftbquests/normal"
        game.put("$book/chapters/index.snbt", "{ index: [I;16] }")
        game.put("$book/chapters/00000010/chapter.snbt", "{ title: \"&6Wood\", description: [\"The first\nsteps\"], icon: \"minecraft:log\" }")
        game.put(
            "$book/chapters/00000010/6ac67b94.snbt",
            "{ title: \"Punch\", description: \"One foot\", text: [\"Hit it.\", \"\", \"Twice.\"], x: 0.0d, tasks: [{ uid: 257, title: \"Done\" }], rewards: [{ uid: -1, type: \"xp\" }] }",
        )
        val stone = mapOf("title" to "Stone", "x" to 1.5, "text" to emptyList<Any>(), "rewards" to listOf(mapOf("uid" to 0x7fffffff, "title" to "A pickaxe")))
        game.put("config/ftbquests/expert/chapters/00000020/0000000a.nbt", nbt(stone))
        game.put("$book/chapters/00000010/broken.nbt", "no such thing")
        val quests = Quests(game)
        assertEquals<Map<*, *>>(
            mapOf(
                "quest.0000000a.title" to "Stone", "reward.7fffffff.title" to "A pickaxe",
                "quest.6ac67b94.title" to "Punch", "quest.6ac67b94.quest_subtitle" to "One foot",
                "quest.6ac67b94.quest_desc.0" to "Hit it.", "quest.6ac67b94.quest_desc.2" to "Twice.", "task.00000101.title" to "Done",
                "chapter.00000010.title" to "&6Wood", "chapter.00000010.chapter_subtitle.0" to "The first\nsteps",
            ),
            quests.english,
        )
        assertEquals(setOf("0000000a", "6ac67b94", "00000010"), quests.ids)
        val list = "quest.6ac67b94.quest_desc"
        assertEquals(
            hashes("Punch" to "때려요", "Hit it." to "쳐요.", "Twice." to "두 번."),
            byHash("quest.6ac67b94.title" to row("때려요"), "$list.0" to row("쳐요."), "$list.2" to row("두 번.")),
        )
    }
}
