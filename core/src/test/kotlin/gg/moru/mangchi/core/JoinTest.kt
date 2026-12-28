package gg.moru.mangchi.core

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JoinTest {
    private val installed = Installed().apply {
        namespaces += "create"
        english["create"] = hashMapOf(
            "shaft" to "Shaft", "speed" to "Speed: %s", "of" to "%1\$s of %2\$s", "cog" to "Cogwheel", "half" to "50% off",
        )
    }
    private val join = Join(installed, "ko_kr")

    private fun texts(vararg lines: Pair<String, List<Row>>) = Texts(mapOf(*lines), emptyMap())

    private fun row(text: String, source: String? = null, corrects: Boolean = false) =
        Row(text, source?.let(SourceHash::hex), corrects)

    @Test
    fun `a line goes where its English is the same`() {
        val lines = join.lang(
            "create",
            listOf(
                texts(
                    "shaft" to listOf(row("축", "Shaft")),
                    "cog" to listOf(row("큰 톱니", "Big Cog")),
                    "gone" to listOf(row("없음", "Gone")),
                ),
            ),
        )
        assertEquals(mapOf("shaft" to "축"), lines)
        assertEquals(1, join.count.changed)
        assertEquals(1, join.count.missing)
    }

    @Test
    fun `the next row stands in for one that does not fit`() {
        val rows = listOf(row("옛 축", "Old Shaft"), row("축"), row("다른 축", "Shaft"))
        assertEquals(mapOf("shaft" to "축"), join.lang("create", listOf(texts("shaft" to rows))))
    }

    @Test
    fun `a new name that a translation leaves in English is not one that nobody has translated`() {
        installed.renamed["create"] = hashSetOf("shaft", "cog")
        val lines = join.lang("create", listOf(texts("shaft" to listOf(row("Shaft", "Shaft")))))
        assertEquals(mapOf("shaft" to "Shaft", "mangchi.same.shaft" to "", "cog" to "Cogwheel"), lines)
        assertEquals(1, join.part("create", lines, null).ours)
    }

    @Test
    fun `letters, icons and colors stay, and so does an abbreviation that the mod keeps`() {
        installed.english["create"] = hashMapOf(
            "small" to "S", "icon" to "§f\uea01", "color" to "abc123", "level" to "Lv.", "quest" to "Lv. 5", "times" to "%s x%s",
            "chinese" to "轴", "infinite" to "∞", "facade" to "Facade",
        )
        installed.own["create"] = hashMapOf("level" to "Lv.", "facade" to "Facade")
        val rows = mapOf(
            "small" to "남", "icon" to "체력", "color" to "백룸", "level" to "레벨", "quest" to "레벨 5", "times" to "%s %s개",
            "chinese" to "축", "facade" to "파사드",
        ).mapValues { listOf(row(it.value)) } + ("infinite" to listOf(row("무한", corrects = true)))
        val lines = join.lang("create", listOf(Texts(rows, emptyMap())))
        assertEquals(mapOf("quest" to "레벨 5", "times" to "%s %s개", "chinese" to "축", "facade" to "파사드", "infinite" to "무한"), lines)
    }

    @Test
    fun `a sentence over several lines goes where all of them are the same`() {
        installed.english["create"] = hashMapOf(
            "tip.09" to "Turns", "tip.10" to "for %s", "lore[0]" to "One", "lore[1]" to "Two", "alone" to "Apple\nPear",
        )
        val lines = join.lang(
            "create",
            listOf(
                texts(
                    "tip.09" to listOf(row("%s 동안\n돌아요", "Turns\nfor %s"), row("돌아\n%s 동안", "Turns\nfor %s"), row("돈다")),
                    "tip.10" to listOf(row("%s초")),
                    "lore[0]" to listOf(row("하나\n둘", "One\nThree"), row("일", "One")),
                    "alone" to listOf(row("사과\n배", "Apple\nPear")),
                ),
            ),
        )
        assertEquals(mapOf("tip.09" to "돌아", "tip.10" to "%s 동안", "lore[0]" to "일", "alone" to "사과\n배"), lines)
    }

    @Test
    fun `a line that fills in something else is left out`() {
        val lines = join.lang(
            "create",
            listOf(
                texts(
                    "speed" to listOf(row("속도", "Speed: %s")),
                    "of" to listOf(row("%2\$s 가운데 %1\$s")),
                    "half" to listOf(row("50% 할인")),
                ),
            ),
        )
        assertEquals(mapOf("of" to "%2\$s 가운데 %1\$s", "half" to "50% 할인"), lines)
        assertEquals(1, join.count.slots)
    }

    @Test
    fun `a line the game would show with its placeholders is left out`() {
        installed.english["create"] = hashMapOf("chance" to "%s%% chance", "half" to "50% off", "more" to "%s of 100%", "less" to "%s for 5%")
        val lines = join.lang(
            "create",
            listOf(
                texts(
                    "chance" to listOf(row("%s% 확률"), row("확률 %s%%")),
                    "half" to listOf(row("50% 할인")),
                    "more" to listOf(row("100% 가운데 %s")),
                    "less" to listOf(row("5%%에 %s")),
                ),
            ),
        )
        assertEquals(mapOf("chance" to "확률 %s%%", "half" to "50% 할인", "more" to "100% 가운데 %s", "less" to "5%%에 %s"), lines)
    }

    /** Knows two lines. */
    private object TestOrder : WordOrder {
        override fun load(folder: Path) = Unit

        override fun right(language: String, english: String, line: String) = when (line) {
            "%s쪽 중 %s쪽" -> "%2\$s쪽 중 %1\$s쪽"
            "%s의 %s" -> null
            else -> line
        }
    }

    @Test
    fun `values the wrong way round get numbers, or the next row stands in`() {
        installed.english["create"] = hashMapOf(
            "page" to "Page %s of %s", "tip.1" to "Page %s of %s", "tip.2" to "Turn", "of" to "%s of %s", "speed" to "Speed: %s",
        )
        val other = texts("of" to listOf(row("%s의 %s")))
        val turned = texts(
            "page" to listOf(row("%s쪽 중 %s쪽")),
            "tip.1" to listOf(row("%s쪽 중 %s쪽\n넘겨요", "Page %s of %s\nTurn")),
            "of" to listOf(row("%s의 %s"), row("%2\$s 가운데 %1\$s")),
            "speed" to listOf(row("속도: %s")),
        )
        val join = Join(installed, "ko_kr", TestOrder)
        val lines = join.lang("create", listOf(other, turned))
        val page = "%2\$s쪽 중 %1\$s쪽"
        assertEquals(mapOf("page" to page, "tip.1" to page, "tip.2" to "넘겨요", "of" to "%2\$s 가운데 %1\$s", "speed" to "속도: %s"), lines)
        assertEquals(2, join.count.turned)
        assertEquals(1, join.source(mapOf("page" to page), listOf(other, turned)))
    }

    @Test
    fun `a long line takes no longer than its length`() {
        val began = System.nanoTime()
        assertEquals(emptySet(), Slots.of("%" + "0".repeat(200_000)))
        assertEquals(emptySet(), Slots.of("%1".repeat(100_000)))
        assertEquals(setOf("1d", "2s"), Slots.of("%05d %2\$-3s 100%% 10% 넉백"))
        assertTrue(Slots.hasLoose("%1".repeat(100_000)))
        // By the square of the length it would be minutes.
        assertTrue(System.nanoTime() - began < 10_000_000_000)
    }

    @Test
    fun `a mod's own translation stays unless it is English or corrected`() {
        installed.own["create"] = hashMapOf(
            "shaft" to "샤프트", "cog" to "Cogwheel", "speed" to "빠르기: %s", "half" to "50% cheaper", "of" to "",
        )
        val lines = join.lang(
            "create",
            listOf(
                texts(
                    "shaft" to listOf(row("축", "Shaft")),
                    "cog" to listOf(row("톱니바퀴", "Cogwheel")),
                    "speed" to listOf(row("속도: %s", "Speed: %s", corrects = true)),
                    // An older English, and a line somebody left empty.
                    "half" to listOf(row("50% 할인", "50% off")),
                    "of" to listOf(row("%2\$s 가운데 %1\$s", "%1\$s of %2\$s")),
                ),
            ),
        )
        assertEquals(
            mapOf("cog" to "톱니바퀴", "speed" to "속도: %s", "half" to "50% 할인", "of" to "%2\$s 가운데 %1\$s"),
            lines,
        )
        assertEquals(1, join.count.own)
    }

    @Test
    fun `the modpack's translation comes before the mod's`() {
        val modpack = texts("shaft" to listOf(row("팩의 축", "Shaft")), "cog" to listOf(row("틀린 원문", "Gear")))
        val mod = texts("shaft" to listOf(row("축", "Shaft")), "cog" to listOf(row("톱니바퀴", "Cogwheel")))
        assertEquals(mapOf("shaft" to "팩의 축", "cog" to "톱니바퀴"), join.lang("create", listOf(modpack, mod)))
    }

    @Test
    fun `texts in code need no line in the mod's files`() {
        val lines = join.lang("create", listOf(texts("moru.create.5c1f000000000000" to listOf(row("박힌 글자")))))
        assertEquals(mapOf("moru.create.5c1f000000000000" to "박힌 글자"), lines)
    }

    @Test
    fun `pages go only beside an English page the mod has`() {
        installed.pages += listOf(
            "create/patchouli_books/guide/en_us/entries/start.json",
            "create/patchouli_books/guide/en_us/entries/own.json",
            "create/patchouli_books/guide/ko_kr/entries/own.json",
            "create/ae2guide/index.md",
        )
        installed.namespaces += "guideme"
        val pages = mapOf(
            "patchouli_books/guide/ko_kr/entries/start.json" to "a",
            "patchouli_books/guide/ko_kr/entries/own.json" to "b",
            "patchouli_books/guide/ko_kr/entries/gone.json" to "c",
            "patchouli_books/guide/ja_jp/entries/start.json" to "d",
            "patchouli_books/guide/ko_kr/../../../../../x/start.json" to "e",
            "ae2guide/_ko_kr/index.md" to "f",
            "textures/item/shaft.png" to "g",
            "patchouli_books/guide/ko_kr/" + "a".repeat(5_000_000) + ".json" to "h",
        )
        assertEquals(
            mapOf("create/patchouli_books/guide/ko_kr/entries/start.json" to "a", "create/ae2guide/_ko_kr/index.md" to "f"),
            join.pages("create", listOf(Texts(emptyMap(), pages))),
        )
    }

    @Test
    fun `a page made for another version of the mod gives only its texts`() {
        val english = """{"name": "Wild Boar", "icon": "mod:wild_boar_egg", "category": "beasts", "sortnum": 1.5, "pages": [
            {"type": "text", "text": "It runs."}, {"type": "mod:beast", "entity": "mod:wild_boar", "text": "Boar"}]}"""
        installed.pages += "mod/patchouli_books/guide/en_us/entries/boar.json"
        installed.originals["mod/patchouli_books/guide/en_us/entries/boar.json"] = english
        fun shown(page: String) =
            join.pages("mod", listOf(Texts(emptyMap(), mapOf("patchouli_books/guide/ko_kr/entries/boar.json" to page)))).values.singleOrNull()

        val same = english.replace("Wild Boar", "멧돼지").replace("It runs.", "달려요.").replace("Boar", "멧돼지")
        assertEquals(same, shown(same))
        assertEquals(
            """{"name":"멧돼지","icon":"mod:wild_boar_egg","category":"beasts","sortnum":1.5,"pages":[""" +
                """{"type":"text","text":"달려요."},{"type":"mod:beast","entity":"mod:wild_boar","text":"멧돼지"}]}""",
            shown(same.replace("wild_boar", "boar").replace("\"beasts\"", "\"mod:beasts\"").replace(", \"sortnum\": 1.5", ", \"secret\": true")),
        )
        // With one page less it is still a page of the same, as long as it names nothing else.
        val shorter = """{"name": "멧돼지", "icon": "mod:wild_boar_egg", "category": "beasts", "sortnum": 1.5, "pages": [{"type": "text", "text": "달려요."}]}"""
        assertEquals(shorter, shown(shorter))
        assertEquals(
            """{"name":"멧돼지","icon":"mod:wild_boar_egg","category":"beasts","sortnum":1.5,"pages":[""" +
                """{"type":"text","text":"It runs."},{"type":"mod:beast","entity":"mod:wild_boar","text":"Boar"}]}""",
            shown(shorter.replace("\"text\", ", "\"mod:run\", ")),
        )
        assertEquals(null, shown("{\"name\": "))
    }

    @Test
    fun `pages of a guide that knows no languages take the place of the English ones`() {
        installed.pages += listOf("ae2/ae2guide/index.md", "ae2/ae2guide/own.md", "ae2/ae2guide/_ko_kr/own.md", "ae2/patchouli_books/guide/en_us/start.json")
        val pages = mapOf(
            "ae2guide/_ko_kr/index.md" to "a", "ae2guide/_ko_kr/own.md" to "b", "ae2guide/_ko_kr/gone.md" to "c",
            "patchouli_books/guide/ko_kr/start.json" to "d",
        )
        assertEquals(
            mapOf("ae2/ae2guide/index.md" to "a", "ae2/patchouli_books/guide/ko_kr/start.json" to "d"),
            join.pages("ae2", listOf(Texts(emptyMap(), pages))),
        )
    }

    @Test
    fun `a page that a mod has translated by half gets the rest`() {
        val english = """{"name": "Start", "icon": "mod:book", "pages": [{"type": "text", "text": "Read on."}, "The end."]}"""
        val half = """{"name": "시작", "icon": "mod:book", "pages": [{"type": "text", "text": "Read on."}, "The end."]}"""
        val ours = """{"name": "출발", "icon": "mod:book", "pages": [{"type": "text", "text": "더 읽어요."}, "끝."]}"""
        val path = "mod/patchouli_books/guide/%s/entries/start.json"
        installed.pages += listOf(path.format("en_us"), path.format("ko_kr"))
        installed.originals[path.format("en_us")] = english
        fun page(theirs: String, said: String = ours): String? {
            installed.translated[path.format("ko_kr")] = theirs
            return join.pages("mod", listOf(Texts(emptyMap(), mapOf(path.format("ko_kr").substringAfter("/") to said)))).values.singleOrNull()
        }
        assertEquals("""{"name":"시작","icon":"mod:book","pages":[{"type":"text","text":"더 읽어요."},"끝."]}""", page(half))
        assertEquals(null, page(ours))
        // With nothing but the same words for what is left, the mod's page says all there is, and is ours too.
        val whole = half.replace("Read on.", "더 읽어요.")
        assertEquals(whole, page(whole, ours.replace("끝.", "The end.")))
        assertEquals(null, page(half.replace("Read on.", "더 읽어요.").replace("The end.", "끝이에요."), english))
        // Pages it had no Korean for, or not yet.
        assertEquals("""{"name":"시작","pages":[{"type":"text","text":"더 읽어요."},"끝."]}""", page("""{"name": "시작", "pages": []}"""))
        // Another page stands there, and what comes after it is not known.
        assertEquals(null, page("""{"name": "시작", "pages": [{"type": "image", "text": "그림이에요."}]}"""))
        assertEquals(ours, page("no page"))
    }

    @Test
    fun `books of Oracle Index have their languages in a folder of their own`() {
        val book = "oracle_index/books/swords"
        installed.pages += listOf("$book/content/start.mdx", "$book/content/_meta.json", "$book/.content/deep/a.mdx")
        installed.originals["$book/content/_meta.json"] = """{"start.mdx": "Getting Started"}"""
        val pages = mapOf(
            "books/swords/translated/ko_kr/content/start.mdx" to "# 시작",
            "books/swords/translated/ko_kr/content/_meta.json" to """{"start.mdx": "시작하기", "gone.mdx": "없는 쪽"}""",
            "books/swords/.translated/ko_kr/.content/deep/a.mdx" to "# 깊은 곳",
            "books/swords/translated/ko_kr/content/gone.mdx" to "# 없음",
            "books/swords/translated/ja_jp/content/start.mdx" to "# 始め",
        )
        assertEquals(
            mapOf(
                "$book/translated/ko_kr/content/start.mdx" to "# 시작",
                "$book/translated/ko_kr/content/_meta.json" to """{"start.mdx":"시작하기"}""",
                "$book/.translated/ko_kr/.content/deep/a.mdx" to "# 깊은 곳",
            ),
            join.pages("oracle_index", listOf(Texts(emptyMap(), pages))),
        )
        assertTrue(Pages.isEnglish("$book/content/_meta.json") && !Pages.isEnglish("$book/translated/ko_kr/content/_meta.json"))
    }
}
