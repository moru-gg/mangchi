package gg.moru.mangchi.core

import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** Somebody looks at what there is and takes another translation than the site would. */
class ChoosingTest {
    @TempDir
    lateinit var folder: Path

    private val server = TestSite()
    private val computer = System.getProperty("user.language")
    private val opened = ArrayList<Choosing>()

    private val automatic = gzip("""{"lang":{"shaft":[["축"]],"cog":[["톱니"]],"own":[["우리 말"]]}}""")
    private val other = gzip("""{"lang":{"shaft":[["회전축"]],"own":[["다른 말"]]}}""")
    private val quests = gzip("""{"mods":{"create":{"lang":{"shaft":[["팩의 축"]]}}},"quests":{"quest.0B.title":[["첫걸음"]]}}""")
    private val questsToo = gzip("""{"mods":{},"quests":{"quest.0B.title":[["처음"]]}}""")

    @BeforeTest
    fun aGame() {
        System.setProperty("user.language", "ko")
        folder.put(
            "mods/create.jar",
            zip(
                "META-INF/mods.toml" to "[[mods]]\nmodId=\"create\"\ndisplayName='Create'\n",
                "assets/create/lang/en_us.json" to """{"shaft":"Shaft","cog":"Cog","own":"Own words"}""",
                "assets/create/lang/ko_kr.json" to """{"own":"모드의 말"}""",
            ),
        )
        serve(ofCreate = listOf("auto" to automatic, "other" to other))
    }

    @AfterTest
    fun close() {
        opened.forEach { it.close() }
        server.close()
        endWorkers()
        System.setProperty("user.language", computer)
    }

    private fun place(file: ByteArray) = "\"${sha256(file)}\",${file.size}"

    /** @param now what the site itself has chosen for Create */
    private fun serve(ofCreate: List<Pair<String, ByteArray>>, marks: String? = null, now: ByteArray = automatic) {
        val people = mapOf("auto" to "하나", "other" to "둘", "quests" to "셋", "questsToo" to "넷")
        val ids = people.keys.toList()
        val index = """{"format":1,"files":{"create":[${place(now)},[0]]},
            "modpacks":[${if (marks == null) "" else "{\"file\":[${place(quests)},[2]],\"marks\":[$marks]}"}],
            "packs":[["auto","Create","하나","model"],["other","Create","둘","hand"],["quests","팩","셋","model"]]}"""
        val packs = ids.joinToString(",") { """{"id":"$it","kind":"${if (it.startsWith("quests")) "modpack" else "mod"}","name":"$it","uploader":"${people[it]}"}""" }
        val choices = """{"format":1,"files":{"create":[${ofCreate.joinToString(",") { (id, file) -> "[${ids.indexOf(id)},${place(file)},2]" }}]},
            "modpacks":[{"files":[[2,${place(quests)},2],[3,${place(questsToo)},1]],"marks":[${marks ?: "\"FF\""}]}],"packs":[$packs]}"""
        server.serve(
            listOf(now, automatic, other, quests, questsToo).associateBy { "files/${sha256(it)}.json.gz" } +
                mapOf("1.20.1/forge/ko_kr.json.gz" to gzip(index), "1.20.1/forge/ko_kr/choices.json.gz" to gzip(choices)),
        )
    }

    private fun start() = Supply(Game(Loader.FORGE, "1.20.1", folder, Said()), server.address, 5_000).apply {
        start()
        await()
    }

    private fun Supply.lines(name: String = "create"): Map<*, *> =
        Json.read(String(pack!!.open("assets/$name/lang/ko_kr.json").use { it.readBytes() }, Charsets.UTF_8)) as Map<*, *>

    private fun Supply.look() = choosing()!!.also { opened += it }

    /** What the screen does, frame after frame. */
    private fun <T : Any> until(what: () -> T?): T {
        val end = System.nanoTime() + 30_000_000_000
        while (System.nanoTime() < end) what()?.let { return it } ?: Thread.sleep(10)
        error("it never came")
    }

    private fun Choosing.takeAndWait(mod: Mod?, id: String?) {
        val all = until { (if (mod == null) ofModpack() else candidates(mod)).ifEmpty { null } }
        choose(mod, id?.let { all.single { candidate -> candidate.of.credit.id == it } })
        until { if (isChanging) null else true }
        assertFalse(hasFailed)
    }

    private fun Supply.create() = overview!!.mods.single()

    @Test
    fun `what is chosen goes over the site's choice and the mod's own words, now and at the next start`() {
        val supply = start()
        assertEquals(mapOf("shaft" to "축", "cog" to "톱니"), supply.lines())
        assertEquals("하나", supply.overview!!.parts.single().by?.author)
        var changes = 0
        supply.whenChanged { changes++ }

        val choosing = supply.look()
        choosing.takeAndWait(supply.create(), "other")
        val chosen = mapOf("shaft" to "회전축", "own" to "다른 말", "cog" to "톱니")
        assertEquals(chosen, supply.lines())
        assertEquals("둘", supply.overview!!.parts.single().by?.author)
        assertEquals("other", choosing.chosen(supply.create()))
        assertEquals(1, changes)

        server.asked.clear()
        val next = start()
        assertEquals(chosen, next.lines())
        assertEquals(emptyList(), server.asked)

        next.look().takeAndWait(next.create(), null)
        assertEquals(mapOf("shaft" to "축", "cog" to "톱니"), next.lines())
        assertEquals("{\"format\":1,\"chosen\":{}}", String(folder.resolve("${About.ID}/settings.json").toFile().readBytes()))
    }

    @Test
    fun `a difference says what would be another text and leaves everything as it is`() {
        val supply = start()
        val choosing = supply.look()
        val other = until { choosing.candidates(supply.create()).find { it.of.credit.id == "other" } }
        val difference = until { choosing.difference(other) }
        assertEquals(
            listOf(Triple("Own words", "모드의 말", "다른 말"), Triple("Shaft", "축", "회전축")),
            difference.some.map { Triple(it.english, it.now, it.then) },
        )
        assertEquals(mapOf("shaft" to "축", "cog" to "톱니"), supply.lines())
        assertFalse(folder.resolve("${About.ID}/settings.json").toFile().exists())
    }

    @Test
    fun `another translation of the whole modpack`() {
        folder.put("config/ftbquests/quests/chapters/one.snbt", "{\n\tid: \"0A\"\n\tquests: [{\n\t\tid: \"0B\"\n\t\ttitle: \"First Steps\"\n\t}]\n}")
        serve(ofCreate = listOf("auto" to automatic), marks = "\"0A\",\"0B\"")
        val supply = start()
        val first = "moru.shown.${SourceHash.hex("First Steps")}"
        assertEquals(mapOf(first to "첫걸음"), supply.lines(About.ID))
        assertEquals("셋", supply.overview!!.modpack?.author)

        val choosing = supply.look()
        val difference = until { choosing.ofModpack().find { it.of.credit.id == "questsToo" } }.let { until { choosing.difference(it) } }
        assertEquals("첫걸음" to "처음", difference.some.single().let { it.now to it.then })
        choosing.takeAndWait(null, "questsToo")
        assertEquals(mapOf(first to "처음"), supply.lines(About.ID))
        // What the chosen one does not have comes from the others, as before.
        assertEquals("팩의 축", supply.lines()["shaft"])
    }

    @Test
    fun `a launcher can choose before the game starts`() {
        folder.put("${About.ID}/settings.json", """{"format":1,"theirs":7,"chosen":{"ko_kr":{"mods":{"create":"other","gone":"x"}}}}""")
        val supply = start()
        assertEquals("회전축", supply.lines()["shaft"])
        assertEquals(emptySet(), supply.overview!!.gone)
        supply.look().takeAndWait(supply.create(), "auto")
        assertTrue("\"theirs\":7" in String(folder.resolve("${About.ID}/settings.json").toFile().readBytes()))
    }

    @Test
    fun `a chosen translation that the site has no longer gives way to the site's choice`() {
        val supply = start()
        supply.look().takeAndWait(supply.create(), "other")
        serve(ofCreate = listOf("auto" to automatic))
        // Another mod, so there has to be another pack.
        folder.put("mods/more.jar", zip("assets/more/lang/en_us.json" to """{"thing":"Thing"}"""))
        val next = start()
        assertEquals("회전축", next.lines()["shaft"], "it was never asked again while it was here")

        val choosing = next.look()
        until { if (choosing.candidates(next.overview!!.mods.first()).size == 1) true else null }
        folder.put("mods/evenmore.jar", zip("assets/evenmore/lang/en_us.json" to """{"thing":"Thing"}"""))
        val last = start()
        assertEquals("축", last.lines()["shaft"])
        assertEquals(setOf("create"), assertNotNull(last.overview).gone)
    }

    @Test
    fun `who has chosen nothing never asks what there is`() {
        start()
        assertTrue(server.asked.none { it.endsWith("choices.json.gz") })
    }

    @Test
    fun `with updates turned off what is new waits until somebody takes it`() {
        start().turn(Switch.UPDATES, false)
        val state = folder.resolve("${About.ID}/state.json").toFile()
        until { if ("packIsAll" in state.readText()) true else null }
        state.writeText(state.readText().replace(Regex("\"checkedAt\":\\d+"), "\"checkedAt\":1"))
        val newer = gzip("""{"lang":{"shaft":[["새 축"]]}}""")
        serve(ofCreate = listOf("auto" to newer), now = newer)

        val supply = start()
        supply.gameIsUp()
        until { if (supply.hasNews()) true else null }
        assertEquals("축", supply.lines()["shaft"])

        val choosing = supply.look()
        assertEquals(1, choosing.news?.mods)
        choosing.takeNews()
        until { if (supply.hasNews()) null else true }
        assertEquals("새 축", supply.lines()["shaft"])
        until { if (choosing.isChanging) null else true }
        assertFalse(choosing.hasFailed)
    }
}
