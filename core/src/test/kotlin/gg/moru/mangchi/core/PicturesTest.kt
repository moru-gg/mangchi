package gg.moru.mangchi.core

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** A game that loads pictures by their names, whose files are just their words. */
class PicturesTest : Textures {
    @TempDir
    lateinit var folder: Path

    private val server = TestSite()
    private val log = Said()
    private val files = ConcurrentHashMap<String, ByteArray>()
    private val changed = CopyOnWriteArrayList<String>()

    /** How often nobody can read a file yet. */
    private var isClosed = 0

    override fun file(name: String): ByteArray? {
        if (isClosed-- > 0) throw IOException("closed")
        return files[name]
    }

    override fun changed(name: String) {
        changed += name
    }

    @BeforeTest
    fun begin() {
        TestPainter.asked.clear()
        TestPainter.answer = TestPainter::drawn
    }

    @AfterTest
    fun close() {
        server.close()
        endWorkers()
    }

    private fun recipe(of: String, kind: String? = null) =
        """{${kind?.let { "\"kind\":\"$it\"," }.orEmpty()}"of":"${sha256(of.toByteArray())}","coarse":false,"pieces":[{"box":[1,2.5,3,4],"text":"글"}]}"""

    /** A pack that has a recipe for each of these pictures of a modpack, which the game has too. */
    private fun pack(vararg words: String): Pack {
        for (word in words) files["atm:quests/$word.png"] = word.toByteArray()
        return Pack.Builder().apply {
            add(Pack.pictures("atm"), words.joinToString(",", "{", "}") { "\"quests/$it.png\":[${recipe(it)}]" })
        }.build()
    }

    private fun start(pack: Pack?, isUp: CountDownLatch = CountDownLatch(0), path: Path = folder): Pictures {
        val pictures = Pictures(folder, Folder(path, log), Site(server.address), log, isUp, rest = 0) { pack?.let { "ko_kr" to it } }
        pictures.look()
        pictures.start(this) {}
        return pictures
    }

    private fun Pictures.load(word: String) = instead("atm:quests/$word.png", files.getValue("atm:quests/$word.png"))?.let(::String)

    private fun await(what: () -> Boolean) {
        val until = Deadline.after(10_000)
        while (!what()) if (until.left == 0L) throw AssertionError("nothing happened: ${log.lines}") else Thread.sleep(5)
    }

    private fun awaitEnd() = await { log.lines.any { "pictures are in" in it } }

    @Test
    fun `a picture is drawn once, and the next start has it from the beginning`() {
        val pack = pack("basics")
        val first = start(pack)
        assertTrue(first.has("atm:quests/basics.png"))
        await { "atm:quests/basics.png" in changed }
        assertEquals("basics in Korean", first.load("basics"))

        val next = start(pack, isUp = CountDownLatch(1))
        assertEquals("basics in Korean", next.load("basics"))
        assertEquals(listOf("basics"), TestPainter.asked)
    }

    @Test
    fun `what somebody has come to is drawn first`() {
        val isUp = CountDownLatch(1)
        val pictures = start(pack("a", "b", "c"), isUp)
        assertNull(pictures.load("c"))
        isUp.countDown()
        awaitEnd()
        assertEquals(listOf("c", "a", "b"), TestPainter.asked)
    }

    @Test
    fun `pages in other languages are drawn only when somebody opens one`() {
        val pictures = start(pack("_ja_jp/a", "_ko_kr/a", "a"))
        awaitEnd()
        assertEquals(listOf("_ko_kr/a", "a"), TestPainter.asked)
        await { pictures.load("_ja_jp/a") == "_ja_jp/a in Korean" }
    }

    @Test
    fun `a picture of another version stays as it is`() {
        val pictures = start(pack("basics").also { files["atm:quests/basics.png"] = "new basics".toByteArray() })
        assertNull(pictures.load("basics"))
        awaitEnd()
        assertEquals(emptyList(), TestPainter.asked)
        assertEquals(emptyList(), changed)
    }

    @Test
    fun `fonts come when they are needed, with their licence`() {
        val font = "a font".toByteArray()
        val hash = sha256(font)
        server.serve(mapOf("fonts/$hash.gz" to gzip("a font"), "fonts/$hash.txt" to "OFL".toByteArray()))
        TestPainter.answer = { picture, fonts ->
            if (Files.exists(fonts.resolve("$hash.ttf"))) TestPainter.drawn(picture, fonts) else Drawn.Fonts(listOf(hash))
        }
        val pictures = start(pack("a", "b"))
        awaitEnd()
        assertEquals("a in Korean", pictures.load("a"))
        assertEquals("b in Korean", pictures.load("b"))
        assertEquals(listOf("fonts/$hash.gz", "fonts/$hash.txt"), server.asked)
        assertEquals("OFL", String(Files.readAllBytes(folder.resolve("fonts/$hash.txt"))))
    }

    @Test
    fun `a font the launcher has is not fetched`() {
        val (font, damaged) = sha256("a font".toByteArray()) to sha256("another".toByteArray())
        folder.put("app/fonts/$font", "a font")
        folder.put("app/fonts/$damaged", "half of it")
        folder.put("launcher.json", "{\"format\":1,\"fonts\":\"${folder.resolve("app/fonts").toString().replace("\\", "\\\\")}\"}")
        server.serve(mapOf("fonts/$damaged.gz" to gzip("another")))
        TestPainter.answer = { picture, fonts ->
            val missing = listOf(font, damaged).filterNot { Files.exists(fonts.resolve("$it.ttf")) }
            if (missing.isEmpty()) TestPainter.drawn(picture, fonts) else Drawn.Fonts(missing)
        }
        val pictures = start(pack("a"))
        awaitEnd()
        assertEquals("a in Korean", pictures.load("a"))
        assertEquals(listOf("fonts/$damaged.gz", "fonts/$damaged.txt"), server.asked)
    }

    @Test
    fun `while the game reads its packs again, a picture only waits`() {
        isClosed = 2
        val pictures = start(pack("a", "b", "c"))
        awaitEnd()
        assertEquals(listOf("c", "a", "b"), TestPainter.asked)
        assertEquals("a in Korean", pictures.load("a"))
    }

    @Test
    fun `without a font the picture waits for the next start`() {
        TestPainter.answer = { _, _ -> Drawn.Fonts(listOf("0".repeat(64))) }
        val pack = pack("a")
        assertNull(start(pack).also { awaitEnd() }.load("a"))
        TestPainter.answer = TestPainter::drawn
        val next = start(pack)
        await { next.load("a") == "a in Korean" }
    }

    @Test
    fun `what cannot be drawn says why, and is not tried again`() {
        TestPainter.answer = { _, _ -> Drawn.Not("the words are not where they should be") }
        val pack = pack("a")
        start(pack)
        awaitEnd()
        assertTrue("atm:quests/a.png: the words are not where they should be" in log.lines.last())
        log.lines.clear()
        assertNull(start(pack).also { awaitEnd() }.load("a"))
        assertEquals(listOf("a"), TestPainter.asked)
    }

    @Test
    fun `half a file is drawn again`() {
        val pack = pack("a")
        start(pack)
        awaitEnd()
        val kept = Files.list(folder.resolve("pictures")).use { it.toArray().single() as Path }
        Files.write(kept, Files.readAllBytes(kept).copyOf(20))
        val next = start(pack)
        await { next.load("a") == "a in Korean" }
        assertEquals(listOf("a", "a"), TestPainter.asked)
    }

    @Test
    fun `what somebody deletes is drawn again when the game wants it`() {
        val pictures = start(pack("a"))
        awaitEnd()
        folder.resolve("pictures").toFile().deleteRecursively()
        await { pictures.load("a") == "a in Korean" }
    }

    @Test
    fun `where nothing can be kept, nothing is drawn over and over`() {
        val pictures = start(pack("a"), path = folder.put("file", "not a folder"))
        awaitEnd()
        repeat(3) { assertNull(pictures.load("a")) }
        pictures.turn(emptySet())
        await { pictures.load("a") == null }
        assertEquals(listOf("a"), TestPainter.asked)
    }

    @Test
    fun `turned off nothing is drawn, and turned on it goes on`() {
        val isUp = CountDownLatch(1)
        val pictures = start(pack("a", "b"), isUp)
        pictures.turn(emptySet())
        isUp.countDown()
        Thread.sleep(200)
        assertEquals(emptyList(), TestPainter.asked)
        pictures.turn(ALL)
        awaitEnd()
        assertEquals(listOf("a", "b"), TestPainter.asked)
    }

    @Test
    fun `what the game has loaded as it was made changes when somebody turns them on`() {
        val pictures = start(pack("a"))
        awaitEnd()
        assertEquals("a in Korean", pictures.load("a"))
        pictures.turn(emptySet())
        // The game reads its packs again.
        pictures.leave("atm:quests/a.png")
        changed.clear()
        pictures.turn(ALL)
        await { "atm:quests/a.png" in changed }
        assertEquals(listOf("a"), TestPainter.asked)
    }

    @Test
    fun `each kind is turned off and on by itself`() {
        val kinds = listOf("guide", "menu", "logo")
        for (kind in kinds) files["atm:$kind.png"] = kind.toByteArray()
        val pack = Pack.Builder().apply { add(Pack.pictures("atm"), kinds.joinToString(",", "{", "}") { "\"$it.png\":[${recipe(it, it)}]" }) }.build()
        val isUp = CountDownLatch(1)
        val pictures = start(pack, isUp)
        pictures.turn(setOf(PictureKind.GUIDE, PictureKind.MENU))
        isUp.countDown()
        awaitEnd()
        assertEquals(listOf("guide", "menu"), TestPainter.asked.sorted())
        assertTrue(log.lines.any { "2 of 3 pictures are in ko_kr, 1 are turned off" in it }, "${log.lines}")
        assertEquals(listOf(true, true, false), kinds.map { pictures.isOn("atm:$it.png") })

        fun draw(kind: String) = pictures.instead("atm:$kind.png", kind.toByteArray())?.let(::String)
        await { draw("menu") == "menu in Korean" }
        assertNull(draw("logo"))
        pictures.turn(setOf(PictureKind.LOGO))
        await { draw("logo") == "logo in Korean" }
        // What was drawn before is still there on the day it is wanted again.
        pictures.turn(ALL)
        await { draw("menu") == "menu in Korean" }
        assertEquals(kinds, TestPainter.asked.sorted().let { asked -> kinds.filter { it in asked } })
        assertEquals(3, TestPainter.asked.size)
    }

    @Test
    fun `in English there are no pictures of ours`() {
        var pack: Pack? = pack("a")
        val pictures = Pictures(folder, Folder(folder, log), Site(server.address), log, CountDownLatch(0), rest = 0) { pack?.let { "ko_kr" to it } }
        pictures.look()
        assertTrue(pictures.has("atm:quests/a.png"))
        pack = null
        pictures.look()
        assertTrue(!pictures.has("atm:quests/a.png"))
    }

    @Test
    fun `a menu's own picture is found by its path in small letters`() {
        folder.put("config/fancymenu/assets/Exit.png", "exit")
        val pack = Pack.Builder().apply { add(Pack.PICTURES_IN_FOLDER, """{"config/fancymenu/assets/exit.png":[${recipe("exit")}]}""") }.build()
        val pictures = start(pack)
        await { "config/fancymenu/assets/exit.png" in changed }
        assertEquals("exit in Korean", pictures.instead("config/fancymenu/assets/exit.png", "exit".toByteArray())?.let(::String))
        assertNull(pictures.original("config/fancymenu/assets/gone.png"))
    }

    @Test
    fun `a path leads to no other place, and nobody draws a thousand pieces`() {
        val piece = """{"box":[1,2,3,4]}"""
        fun of(path: String, count: Int = 1) =
            Recipe.all(Json.read("""{"$path":[{"of":"${"a".repeat(64)}","pieces":[${List(count) { piece }.joinToString(",")}]}]}""")).values.flatten().size
        assertEquals(1, of("textures/a.png"))
        assertEquals(0, of("../a.png"))
        assertEquals(0, of("textures/a.json"))
        assertEquals(0, of("textures/A.png"))
        assertEquals(0, of("textures/a.png", count = 1000))
    }

    private companion object {
        val ALL = PictureKind.values().toSet()
    }
}
