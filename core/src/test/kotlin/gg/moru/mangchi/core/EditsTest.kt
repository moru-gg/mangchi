package gg.moru.mangchi.core

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.io.TempDir

class EditsTest {
    @TempDir
    lateinit var game: Path

    private val said = Said()
    private val made = ArrayList<Edits>()
    private val file get() = game.resolve("mangchi/edits/ko_kr.json")

    private fun edits(language: String = "ko_kr") = Edits(Folder(game.resolve("mangchi"), said), language, said).also { made += it }

    /** Nobody writes into the folder any more when it goes. */
    @AfterEach
    fun end() = made.forEach(Edits::keep)

    private fun edit(key: String, text: String, at: Long = 1, source: String = "Wrench", before: String? = "렌치") = Edit(key, "create", source, before, text, at)

    private fun Edits.texts() = all.associate { it.key to it.text }

    @Test
    fun `what somebody has changed is there at the next start`() {
        val edits = edits()
        edits.put(listOf(edit("item.create.wrench", "스패너", 5)))
        edits.put(listOf(edit("item.create.cog", "톱니", 3, "Cog", null)))
        edits.draft = Draft("item.create.shaft", "축이")
        edits.keep()

        val next = edits()
        assertEquals(listOf("item.create.cog", "item.create.wrench"), next.all.map { it.key }, "in the order they were made")
        val wrench = next["item.create.wrench"]!!
        assertEquals(listOf("create", "Wrench", "렌치", "스패너", 5L), wrench.run { listOf(mod, source, before, text, at) })
        assertNull(next["item.create.cog"]!!.before)
        assertEquals("축이", next.draft?.text)
        assertFalse(next.canUndo)
        assertEquals(emptyList(), edits("ja_jp").all)
        assertEquals(emptyList(), said.lines)
    }

    @Test
    fun `it is kept without anybody asking for it`() {
        edits().put(listOf(edit("a", "스패너")))
        val end = System.nanoTime() + 5_000_000_000
        while (!Files.exists(file) && System.nanoTime() < end) Thread.sleep(5)
        assertEquals(mapOf("a" to "스패너"), edits().texts())
    }

    @Test
    fun `nothing is written as long as nothing is changed`() {
        val edits = edits()
        edits.put(listOf(edit("a", "렌치")))
        edits.drop(listOf("a"))
        edits.undo()
        edits.load(Saved("", 0, null, emptyList()))
        edits.keep()
        assertEquals(0, edits.turn)
        assertFalse(Files.exists(game.resolve("mangchi")))
    }

    @Test
    fun `each step can be taken back, however many texts it has changed`() {
        val edits = edits()
        val told = ArrayList<Set<String>>()
        edits.whenChanged { told += it }
        edits.put(listOf(edit("a", "스패너"), edit("b", "스패너")))
        edits.put(listOf(edit("a", "몽키 스패너", 2)))
        edits.drop(listOf("a", "b", "c"))
        assertEquals(emptyMap(), edits.texts())
        edits.undo()
        assertEquals(mapOf("b" to "스패너", "a" to "몽키 스패너"), edits.texts())
        edits.undo()
        assertEquals(mapOf("a" to "스패너", "b" to "스패너"), edits.texts())
        edits.undo()
        assertEquals(emptyMap(), edits.texts())
        assertFalse(edits.canUndo)
        assertEquals(6, edits.turn)
        assertEquals(listOf(setOf("a", "b"), setOf("a"), setOf("a", "b"), setOf("a", "b"), setOf("a"), setOf("a", "b")), told)
    }

    @Test
    fun `a hundred steps can be taken back`() {
        val edits = edits()
        for (i in 1..150) edits.put(listOf(edit("a", "스패너 $i", i.toLong())))
        repeat(100) { edits.undo() }
        assertEquals("스패너 50", edits["a"]?.text)
    }

    @Test
    fun `a text without its values changes nothing`() {
        val edits = edits()
        val good = edit("a", "%s FE/t 소비", source = "Consumes %s FE/t", before = null)
        val wrong = assertFailsWith<Unfit> { edits.put(listOf(good, edit("b", "소비", source = "Consumes %s FE/t", before = null))) }
        assertEquals("b", wrong.edit.key)
        assertEquals(listOf("%s"), wrong.unlike.missing.map { it.text })
        assertEquals(emptyMap(), edits.texts())
    }

    @Test
    fun `a text for several places is one step, and says again what the translation says`() {
        val edits = edits()
        val rows = listOf("item.a", "item.b").map { TextRow(it, "create", TextKind.ITEM, "Wrench", "렌치", true, null) }
        edits.put(rows, "스패너")
        assertEquals(mapOf("item.a" to "스패너", "item.b" to "스패너"), edits.texts())
        assertEquals("렌치", edits["item.a"]!!.before)
        edits.put(rows, "렌치")
        assertEquals(emptyMap(), edits.texts())
        edits.undo()
        edits.undo()
        assertFalse(edits.canUndo)
    }

    @Test
    fun `a text rests while its English is another one, and stays in the list`() {
        val edits = edits()
        val hash = "moru.create.${SourceHash.hex("Only one train may wait here")}"
        edits.put(listOf(edit("a", "스패너"), edit("b", "톱니", source = "Cog"), edit(hash, "여기서는 열차 하나만", source = "Only one train may wait here")))
        val english = mutableMapOf("a" to "Wrench", "b" to "Cogwheel")
        assertEquals(mapOf("a" to "스패너", hash to "여기서는 열차 하나만"), edits.shown(english::get))
        assertEquals(3, edits.all.size)
        english["b"] = "Cog"
        english -= "a"
        assertEquals(mapOf("b" to "톱니", hash to "여기서는 열차 하나만"), edits.shown(english::get))
        val count = "moru.create.${SourceHash.hex("Only %d trains")}"
        edits.put(listOf(edit(count, "열차 %d대만", source = "Only %d trains")))
        assertEquals("열차 %s대만", edits.shown(english::get)[count], "as it would be in a file that the game has read")
        edits.drop(listOf(count))
        // Somebody has written the wrong English to it.
        edits.put(listOf(edit(hash, "여기서는 열차 하나만", source = "Only two trains may wait here")))
        assertEquals(setOf("b"), edits.shown(english::get).keys)
    }

    @Test
    fun `a draft is gone once its text is put in`() {
        val edits = edits()
        edits.draft = Draft("a", "스패")
        edits.put(listOf(edit("b", "톱니")))
        assertEquals("스패", edits.draft?.text)
        edits.put(listOf(edit("a", "스패너")))
        assertNull(edits.draft)
        edits.keep()
        assertNull(edits().draft)
    }

    @Test
    fun `of two games in one folder neither loses what the other has written`() {
        edits().run {
            put(listOf(edit("both", "처음"), edit("gone", "처음"), edit("kept", "처음"), edit("older", "처음")))
            keep()
        }
        val one = edits()
        val two = edits()
        one.put(listOf(edit("one", "하나", 2), edit("both", "하나", 9), edit("older", "하나", 5)))
        one.drop(listOf("gone"))
        one.keep()
        val told = HashSet<String>()
        two.whenChanged { told += it }
        two.put(listOf(edit("two", "둘", 3), edit("both", "둘", 4), edit("older", "둘", 6)))
        two.keep()

        val all = mapOf("one" to "하나", "two" to "둘", "both" to "하나", "older" to "둘", "kept" to "처음")
        assertEquals(all, edits().texts())
        assertEquals(all, two.texts())
        assertTrue(told.containsAll(setOf("one", "both", "gone")))
        // The first one hears of it with the next text it writes.
        one.put(listOf(edit("last", "하나", 10)))
        one.keep()
        assertEquals(all + ("last" to "하나"), edits().texts())
    }

    @Test
    fun `a damaged file is put aside and not written over`() {
        game.put("mangchi/edits/ko_kr.json", """{"format": 1, "language": "ko_kr", "edits": [{"key": "a", """)
        val edits = edits()
        assertEquals(emptyList(), edits.all)
        edits.put(listOf(edit("b", "스패너")))
        edits.keep()
        assertEquals(mapOf("b" to "스패너"), edits().texts())
        val aside = Files.newDirectoryStream(file.parent, "ko_kr *.json").use { it.single() }
        assertTrue(String(Files.readAllBytes(aside)).endsWith("""{"key": "a", """))
        assertEquals(1, said.lines.size, said.lines.toString())

        val newer = """{"format": 2, "language": "ko_kr", "edits": []}"""
        Files.delete(aside)
        game.put("mangchi/edits/ko_kr.json", newer)
        assertEquals(emptyList(), edits().all)
        assertEquals(newer, Files.newDirectoryStream(file.parent, "ko_kr *.json").use { String(Files.readAllBytes(it.single())) })
    }

    @Test
    fun `a line that somebody has broken by hand is left out once and still there beside it`() {
        val line = """{"key": "%s", "mod": "", "source": "Took %%s ms", "text": "%s", "more": 1}"""
        val whole = """{"format": 1, "language": "ko_kr", "more": {}, "edits": [${line.format("a", "%sms 걸렸어요")}, ${line.format("b", "걸렸어요")}, 7]}"""
        game.put("mangchi/edits/ko_kr.json", whole)
        val edits = edits()
        assertEquals(mapOf("a" to "%sms 걸렸어요"), edits.texts())
        edits.keep()
        edits().keep()
        assertEquals(whole, Files.newDirectoryStream(file.parent, "ko_kr *.json").use { String(Files.readAllBytes(it.single())) })
    }

    @Test
    fun `one can go back to what was kept`() {
        val edits = edits()
        edits.put(listOf(edit("a", "스패너"), edit("b", "톱니", source = "Cog", before = null)))
        val first = edits.save("Craft to Exile 2")
        val second = edits.save("Craft to Exile 2", "저녁")
        assertTrue(second.at > first.at)
        edits.put(listOf(edit("a", "몽키 스패너", 2), edit("c", "축", source = "Shaft")))
        edits.drop(listOf("b"))

        val (evening, unnamed) = edits.saves
        assertEquals(listOf("저녁", "Craft to Exile 2", second.at), evening.run { listOf(name, modpack, at) })
        assertEquals("", unnamed.name)
        assertTrue(Regex("\\d{4}-\\d\\d-\\d\\d \\d\\d-\\d\\d-\\d\\d\\.json").matches(Files.newDirectoryStream(game.resolve("mangchi/edits/saves/ko_kr")).use { it.first() }.fileName.toString()))
        val changes = edits.compare(evening).associate { it.key to (it.now to it.then) }
        assertEquals(mapOf("a" to ("몽키 스패너" to "스패너"), "b" to (null to "톱니"), "c" to ("축" to null)), changes)
        edits.load(evening)
        assertEquals(mapOf("a" to "스패너", "b" to "톱니"), edits.texts())
        assertEquals(emptyList(), edits.compare(evening))
        edits.undo()
        assertEquals(mapOf("a" to "몽키 스패너", "c" to "축"), edits.texts())

        edits.forget(evening)
        assertEquals(listOf(""), edits.saves.map { it.name })
    }

    @Test
    fun `a file goes from one player to the other`() {
        val edits = edits()
        edits.put(listOf(edit("a", "스패너")))
        val file = game.resolve("for you/my texts.json")
        edits.write(file, "Craft to Exile 2")
        val got = edits.read(file)
        assertEquals(listOf("my texts", "Craft to Exile 2"), listOf(got.name, got.modpack))
        assertEquals("스패너", got.edits.single().text)
        edits.forget(got)
        assertTrue(Files.exists(file), "it is his, and no save of ours")
    }

    @Test
    fun `what is none of ours is not taken, and it says why`() {
        val edits = edits()
        fun why(text: String): Unreadable = assertFailsWith { edits.read(game.put("other.json", text)) }
        assertEquals(Unreadable.Reason.NOT_OURS, why("").reason)
        assertEquals(Unreadable.Reason.NOT_OURS, why("[1]").reason)
        assertEquals(Unreadable.Reason.NOT_OURS, why("""{"format": 1, "language": "ko_kr"}""").reason)
        assertEquals(Unreadable.Reason.NOT_OURS, why("""{"language": "ko_kr", "edits": []}""").reason)
        assertEquals(Unreadable.Reason.TOO_NEW, why("""{"format": 2}""").reason)
        assertEquals("ja_jp", why("""{"format": 1, "language": "ja_jp", "edits": []}""").run { language.takeIf { reason == Unreadable.Reason.OTHER_LANGUAGE } })
        assertEquals(Unreadable.Reason.TOO_MANY, why("""{"format": 1, "language": "ko_kr", "edits": [${"0,".repeat(100_000)}0]}""").reason)
        assertEquals(Unreadable.Reason.TOO_LARGE, why(" ".repeat((16 shl 20) + 1)).reason)
        assertEquals(Unreadable.Reason.GONE, assertFailsWith<Unreadable> { edits.read(game.resolve("none.json")) }.reason)
        assertFailsWith<IOException> { edits.write(game.put("file", "").resolve("below.json"), null) }
    }
}
