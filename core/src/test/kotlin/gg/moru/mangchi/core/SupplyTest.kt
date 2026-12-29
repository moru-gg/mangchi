package gg.moru.mangchi.core

import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** A game folder and a site, from the start of the loader to the moment the game reads its packs. */
class SupplyTest {
    @TempDir
    lateinit var folder: Path

    private val server = TestSite()
    private val log = Said()
    private val computer = System.getProperty("user.language")
    private val locale = Locale.getDefault()

    @BeforeTest
    fun aKoreanComputer() {
        System.setProperty("user.language", "ko")
    }

    @AfterTest
    fun close() {
        server.close()
        endWorkers()
        System.setProperty("user.language", computer)
        Locale.setDefault(locale)
    }

    /** Whatever this one speaks. */
    private fun aGermanComputer() {
        System.setProperty("user.language", "de")
        Locale.setDefault(Locale.GERMANY)
    }

    /** What a game still wants to write down goes over what the next one has written. */
    private fun end() = Thread.getAllStackTraces().keys.filter { it.name == About.ID }.forEach {
        it.interrupt()
        it.join(10_000)
    }

    private fun start(patience: Long = 5_000, set: String = "en_us"): Supply {
        val supply = Supply(Game(Loader.FORGE, "1.20.1", folder, log), server.address, patience)
        supply.start()
        supply.settle(set)
        return supply
    }

    private fun Supply.lines(name: String): String? {
        await()
        val pack = pack ?: return null
        val path = "assets/$name/lang/ko_kr.json"
        return if (pack.has(path)) String(pack.open(path).use { it.readBytes() }, Charsets.UTF_8) else null
    }

    private fun mod(name: String, vararg english: Pair<String, String>) {
        val lines = StringBuilder().also { Json.write(mapOf(*english), it) }.toString()
        folder.put("mods/$name.jar", zip("assets/$name/lang/en_us.json" to lines))
    }

    private fun site(files: Map<String, String>, modpacks: String = "[]"): Map<String, ByteArray> {
        val packed = files.mapValues { gzip(it.value) }
        val index = packed.entries.joinToString(",") { (name, file) -> "\"$name\":[\"${sha256(file)}\",${file.size},[0]]" }
        return packed.values.associateBy { "files/${sha256(it)}.json.gz" } +
            ("1.20.1/forge/ko_kr.json.gz" to
                gzip("{\"format\":1,\"files\":{$index},\"modpacks\":$modpacks,\"packs\":[[\"abc\",\"Create\",\"누구\",\"hand\"]]}"))
    }

    private fun line(key: String, english: String, korean: String) =
        "{\"lang\":{\"$key\":[[\"$korean\",\"${SourceHash.hex(english)}\"]]}}"

    private fun modpack(create: String, more: String = "") = gzip("{\"mods\":{\"create\":$create}$more}")

    /** Files of modpacks, each with what the index knows the modpack by. */
    private fun modpacks(vararg files: Pair<ByteArray, String>) = files.joinToString(",", "[", "]") { (file, known) ->
        "{\"file\":[\"${sha256(file)}\",${file.size},[0]],$known}"
    }

    @Test
    fun `the first start has the translations, the next one without asking`() {
        mod("create", "shaft" to "Shaft")
        mod("other", "thing" to "Thing")
        server.serve(site(mapOf("create" to line("shaft", "Shaft", "축"), "unknown" to line("a", "Apple", "가"))))
        val first = start()
        assertEquals("ko_kr", first.settle("en_us"))
        assertEquals("{\"shaft\":\"축\"}", first.lines("create"))
        assertEquals(2, server.asked.size, "asked for ${server.asked}")
        val pack = assertNotNull(first.pack)
        assertEquals("Create — 누구 — https://moru.gg/pack/abc\n", String(pack.open("credits.txt").use { it.readBytes() }))

        server.asked.clear()
        val began = System.nanoTime()
        assertEquals("{\"shaft\":\"축\"}", start().lines("create"))
        assertTrue(System.nanoTime() - began < 4_000_000_000)
        assertEquals(emptyList(), server.asked)
    }

    @Test
    fun `a pack that another build of the same version has made is made again`() {
        mod("create", "shaft" to "Shaft")
        server.serve(site(mapOf("create" to line("shaft", "Shaft", "축"))))
        val made = assertNotNull(start().also { it.lines("create") }.pack).zip
        val state = folder.resolve("${About.ID}/state.json")
        waitFor { "packFits" in String(Files.readAllBytes(state)) }
        end()
        // That one has found nothing in the same mods.
        val poor = Pack.Builder().build().zip
        folder.put("${About.ID}/pack.zip", poor)
        folder.put("${About.ID}/state.json", String(Files.readAllBytes(state)).replace(sha256(made), sha256(poor)).ofAnotherBuild())
        assertEquals("{\"shaft\":\"축\"}", start().lines("create"))
    }

    @Test
    fun `the loader's own texts and the names of tags come with us, where nobody has them already`() {
        fun lang(vararg lines: Pair<String, String>) = StringBuilder().also { Json.write(mapOf(*lines), it) }.toString()
        folder.put("libraries/neoforge.jar", zip(
            "META-INF/neoforge.mods.toml" to "[[mods]]\nmodId=\"neoforge\"\n",
            "assets/c/lang/en_us.json" to lang(
                "tag.item.c.ingots.iron" to "Iron Ingots", "tag.item.c.ingots.gold" to "Bars of Gold",
                "tag.item.c.gems" to "Gems", "tag.item.c.moons" to "Moons",
            ),
            "assets/neoforge/lang/en_us.json" to lang("neoforge.screen.mods.search" to "Search", "neoforge.screen.mods.button.config" to "Config"),
            "assets/neoforge/lang/ko_kr.json" to lang("neoforge.screen.mods.button.config" to "구성"),
        ))
        folder.put("mods/gems.jar", zip("assets/c/lang/ko_kr.json" to lang("tag.item.c.gems" to "원석")))
        mod("create", "shaft" to "Shaft")
        server.serve(site(mapOf("create" to line("shaft", "Shaft", "축"))))
        val game = Game(Loader.FORGE, "1.20.1", folder, log).apply { loaderJar = folder.resolve("libraries/neoforge.jar") }
        val supply = Supply(game, server.address, 5_000)
        supply.start()
        supply.settle("en_us")

        // Not the gold, which has another English by now, and not what has its Korean here.
        assertEquals("{\"tag.item.c.ingots.iron\":\"철 주괴\"}", supply.lines("c"))
        assertEquals("{\"neoforge.screen.mods.search\":\"검색\"}", supply.lines("neoforge"))
        val overview = assertNotNull(supply.overview)
        assertEquals(listOf("create"), overview.parts.map { it.namespace })
        assertEquals(emptyList(), overview.mods.map { it.file }.filter { "neoforge" in it })
    }

    @Test
    fun `where a mod's own language file has an error, the game finds ours under another name`() {
        fun jar(own: String) = zip("assets/create/lang/en_us.json" to "{\"shaft\":\"Shaft\"}", "assets/create/lang/ko_kr.json" to own)
        folder.put("mods/create.jar", jar("{\"shaft\":\"샤프트\",}"))
        // The game does not come to this one any more.
        folder.put("mods/more.jar", zip("assets/create/lang/en_us.json" to "{\"cog\":\"Cog\"}", "assets/create/lang/ko_kr.json" to "{\"cog\":\"톱니\"}"))
        server.serve(site(mapOf("create" to line("shaft", "Shaft", "축"))))
        val broken = start()
        assertEquals<Any?>(mapOf("cog" to "톱니", "shaft" to "축"), Json.read(assertNotNull(broken.lines("mangchi.create"))))
        assertEquals("{\"shaft\":\"축\"}", broken.lines("create"))
        val filter = (Json.read(String(broken.pack!!.open("pack.mcmeta").use { it.readBytes() })) as Map<*, *>)["filter"]
        assertEquals<Any?>(mapOf("block" to listOf(mapOf("namespace" to "^create$", "path" to "^lang/ko_kr\\.json$"))), filter)
        end()

        folder.put("mods/create.jar", jar("{}"))
        val whole = start()
        assertEquals("{\"shaft\":\"축\"}", whole.lines("create"))
        assertNull(whole.lines("mangchi.create"))
    }

    @Test
    fun `what a mod says itself is there although the game cannot read its file`() {
        folder.put("mods/create.jar", zip(
            "assets/create/lang/en_us.json" to """{"shaft":"Shaft","cog":"Cog","belt":"Belt","gear":"Gear","pipe":"Pipe"}""",
            // A comma too few after the first, broken letters in the third, and the last has no end.
            "assets/create/lang/ko_kr.json" to "{\n  \"shaft\": \"샤프트\"\n  \"cog\": \"톱니\\n바퀴\",\r\n  \"belt\": \"攵勴晞 鞓レ\",\n  \"pipe\": \"파이\n}",
        ))
        server.serve(site(mapOf("create" to line("shaft", "Shaft", "축"))))
        val known = start()
        assertEquals<Any?>(mapOf("shaft" to "샤프트", "cog" to "톱니\n바퀴"), Json.read(assertNotNull(known.lines("mangchi.create"))))
        end()

        folder.put("mods/create.jar", zip(
            "assets/create/lang/en_us.json" to """{"shaft":"Shaft"}""", "assets/create/lang/ko_kr.json" to "{\n\"shaft\": \"샤프트\"\n\"cog\": \"톱니\"\n}",
        ))
        server.serve(site(emptyMap()))
        assertEquals<Any?>(mapOf("shaft" to "샤프트", "cog" to "톱니"), Json.read(assertNotNull(start().lines("mangchi.create"))))
    }

    @Test
    fun `a new mod is joined with what is here, and only its file is fetched`() {
        mod("create", "shaft" to "Shaft")
        server.serve(site(mapOf("create" to line("shaft", "Shaft", "축"), "other" to line("thing", "Thing", "것"))))
        assertNull(start().lines("other"))
        mod("other", "thing" to "Thing")
        server.asked.clear()
        val second = start()
        assertEquals("{\"thing\":\"것\"}", second.lines("other"))
        assertEquals("{\"shaft\":\"축\"}", second.lines("create"))
        assertEquals(1, server.asked.size)
    }

    @Test
    fun `without a network the game starts with what is here`() {
        mod("create", "shaft" to "Shaft")
        server.serve(site(mapOf("create" to line("shaft", "Shaft", "축"))))
        start().lines("create")
        server.close()
        mod("other", "thing" to "Thing")
        assertEquals("{\"shaft\":\"축\"}", start().lines("create"))
    }

    @Test
    fun `nobody waits for a site that hangs`() {
        mod("create", "shaft" to "Shaft")
        server.answer = { _, _ -> Thread.sleep(60_000) }
        val began = System.nanoTime()
        assertNull(start(patience = 700).lines("create"))
        assertTrue(System.nanoTime() - began < 4_000_000_000)
    }

    @Test
    fun `files that come late are shown when they are here`() {
        mod("create", "shaft" to "Shaft")
        mod("slow", "thing" to "Thing")
        val files = site(mapOf("create" to line("shaft", "Shaft", "축"), "slow" to line("thing", "Thing", "것")))
        val slow = files.keys.single { it.startsWith("files/") && String(files.getValue(it).let { bytes -> unpack(bytes, 1_000).toByteArray() }).contains("것") }
        val isAwake = CountDownLatch(1)
        server.answer = { exchange, path ->
            if (path == slow) isAwake.await()
            val body = files.getValue(path)
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.write(body)
        }
        val changed = CountDownLatch(1)
        val supply = Supply(Game(Loader.FORGE, "1.20.1", folder, log), server.address, 1_500)
        supply.start()
        assertEquals("{\"shaft\":\"축\"}", supply.lines("create"))
        assertNull(supply.lines("slow"))
        supply.whenChanged { changed.countDown() }
        isAwake.countDown()
        assertTrue(changed.await(10, TimeUnit.SECONDS))
        assertEquals("{\"thing\":\"것\"}", supply.lines("slow"))
    }

    @Test
    fun `a damaged pack is made again`() {
        mod("create", "shaft" to "Shaft")
        server.serve(site(mapOf("create" to line("shaft", "Shaft", "축"))))
        val whole = assertNotNull(start().also { it.lines("create") }.pack).zip
        folder.put("${About.ID}/pack.zip", whole.copyOf(whole.size / 2))
        assertEquals("{\"shaft\":\"축\"}", start().lines("create"))
    }

    @Test
    fun `an index that breaks off or makes no sense is asked for again`() {
        mod("create", "shaft" to "Shaft")
        val whole = site(mapOf("create" to line("shaft", "Shaft", "축")))
        val index = whole.getValue("1.20.1/forge/ko_kr.json.gz")
        for (bad in listOf(ByteArray(0), "<html>".toByteArray(), index.copyOf(index.size / 2))) {
            server.serve(whole + ("1.20.1/forge/ko_kr.json.gz" to bad))
            assertNull(start().lines("create"))
        }
        server.answer = { exchange, _ ->
            exchange.responseHeaders.add("ETag", "\"whole\"")
            exchange.sendResponseHeaders(200, index.size.toLong())
            exchange.responseBody.write(index, 0, index.size / 2)
            exchange.responseBody.flush()
        }
        assertNull(start().lines("create"))
        server.serve(whole)
        assertEquals("{\"shaft\":\"축\"}", start().lines("create"))
    }

    /** As if twelve hours had passed. */
    private fun later() {
        val state = folder.resolve("${About.ID}/state.json")
        waitFor { "packIsAll" in String(Files.readAllBytes(state)) }
        Files.write(state, String(Files.readAllBytes(state)).replace(Regex("\"checkedAt\":\\d+"), "\"checkedAt\":1").toByteArray())
    }

    @Test
    fun `an update that does not come whole changes nothing`() {
        mod("create", "shaft" to "Shaft")
        mod("other", "thing" to "Thing")
        val before = site(mapOf("create" to line("shaft", "Shaft", "축"), "other" to line("thing", "Thing", "것")))
        server.serve(before)
        start().lines("create")

        val after = site(mapOf("create" to line("shaft", "Shaft", "새 축"), "other" to line("thing", "Thing", "새 것")))
        val late = after.keys.first { it.startsWith("files/") }
        server.serve(after - late)
        later()
        val updated = start()
        updated.lines("create")
        server.asked.clear()
        updated.gameIsUp()
        waitFor { late in server.asked }
        waitFor { log.lines.any { it.endsWith("files are not here yet") } }
        assertEquals("{\"shaft\":\"축\"}", updated.lines("create"))
        assertEquals("{\"thing\":\"것\"}", updated.lines("other"))

        // Not even when a mod comes: what is late goes on with what it had.
        mod("third", "a" to "Apple")
        val changed = start()
        assertTrue(changed.lines("create") in listOf("{\"shaft\":\"축\"}", "{\"shaft\":\"새 축\"}"))
        assertTrue(changed.lines("other") in listOf("{\"thing\":\"것\"}", "{\"thing\":\"새 것\"}"))

        server.serve(after)
        later()
        mod("fourth", "a" to "Apple")
        val whole = start()
        assertEquals("{\"shaft\":\"새 축\"}", whole.lines("create"))
        assertEquals("{\"thing\":\"새 것\"}", whole.lines("other"))
    }

    @Test
    fun `a version nobody has translated for has what is right there too`() {
        mod("create", "shaft" to "Shaft", "gear" to "Gear")
        val nearest = site(mapOf("create" to "{\"lang\":{\"shaft\":[[\"축\",\"${SourceHash.hex("Shaft")}\"]],\"gear\":[[\"톱니\"]]}}"))
        fun lines(): Map<String, String> {
            val supply = Supply(Game(Loader.FORGE, "1.20.4", folder, log), server.address, 5_000)
            supply.start()
            supply.settle("en_us")
            supply.lines("create")
            return supply.pack!!.lines("assets/create/lang/ko_kr.json")
        }
        server.serve(nearest)
        // A key without its English may be another thing's in this version.
        assertEquals(mapOf("shaft" to "축"), lines())
        assertEquals(listOf("1.20.4/forge/ko_kr.json.gz", "1.20.1/forge/ko_kr.json.gz"), server.asked.take(2))

        server.serve(nearest + ("1.20.4/forge/ko_kr.json.gz" to nearest.getValue("1.20.1/forge/ko_kr.json.gz")))
        later()
        mod("other", "thing" to "Thing")
        assertEquals(mapOf("shaft" to "축", "gear" to "톱니"), lines())
    }

    @Test
    fun `an index that is not there for a moment is not gone`() {
        mod("create", "shaft" to "Shaft")
        val files = site(mapOf("create" to line("shaft", "Shaft", "축"), "other" to line("thing", "Thing", "것")))
        server.serve(files)
        start().lines("create")
        server.serve(emptyMap())
        later()
        mod("other", "thing" to "Thing")
        assertEquals("{\"shaft\":\"축\"}", start().lines("create"))
        server.serve(files)
        waitFor { start().lines("other") == "{\"thing\":\"것\"}" }
    }

    @Test
    fun `a file that hangs costs its time once`() {
        repeat(40) { mod("mod$it", "a" to "Apple") }
        val files = site((0 until 40).associate { "mod$it" to line("a", "Apple", "가$it") })
        server.answer = { exchange, path ->
            if (path.startsWith("files/")) Thread.sleep(60_000)
            exchange.sendResponseHeaders(200, files.getValue(path).size.toLong())
            exchange.responseBody.write(files.getValue(path))
        }
        val supply = Supply(Game(Loader.FORGE, "1.20.1", folder, log), server.address, 1_000)
        supply.start()
        val began = System.nanoTime()
        waitFor { supply.pack != null }
        // Not once for each of the forty.
        assertTrue(System.nanoTime() - began < 6_000_000_000)

        val state = folder.resolve("${About.ID}/state.json").toFile()
        waitFor { state.exists() && "packFits" in state.readText() }
        val second = Supply(Game(Loader.FORGE, "1.20.1", folder, log), server.address, 5_000)
        second.start()
        val again = System.nanoTime()
        second.await()
        assertTrue(System.nanoTime() - again < 4_000_000_000, "waits every time")
    }

    @Test
    fun `a site too slow for the start is waited for behind the game`() {
        repeat(300) { mod("mod$it", "a" to "Apple") }
        val files = site(mapOf("mod7" to line("a", "Apple", "가")))
        server.answer = { exchange, path ->
            Thread.sleep(100)
            exchange.sendResponseHeaders(200, files.getValue(path).size.toLong())
            exchange.responseBody.write(files.getValue(path))
        }
        // Gives up on the site while the mods are still being read.
        val supply = Supply(Game(Loader.FORGE, "1.20.1", folder, log), server.address, 5)
        supply.start()
        assertNull(supply.lines("mod7"))
        waitFor { supply.pack != null }
        assertEquals("{\"a\":\"가\"}", supply.lines("mod7"))
    }

    @Test
    fun `another language waits until the last one is done with`() {
        mod("create", "shaft" to "Shaft")
        val files = site(mapOf("create" to line("shaft", "Shaft", "축")))
        server.serve(files + ("1.20.1/forge/ja_jp.json.gz" to gzip("{\"format\":1,\"files\":{}}")))
        val supply = Supply(Game(Loader.FORGE, "1.20.1", folder, log), server.address, 5_000)
        supply.start()
        supply.remember("ja_jp")
        supply.remember("en_us")
        supply.remember("ko_kr")
        assertEquals("{\"shaft\":\"축\"}", supply.lines("create"))
        supply.remember("en_us")
        server.close()
        supply.remember("ko_kr")
        assertEquals("{\"shaft\":\"축\"}", supply.lines("create"))
        // Wherever it is in its work.
        for (millis in 0L..40L step 4) {
            supply.remember("ja_jp")
            Thread.sleep(millis)
            supply.remember("ko_kr")
            assertEquals("{\"shaft\":\"축\"}", supply.lines("create"), "after $millis ms")
        }
    }

    @Test
    fun `texts in code are looked for once, when the game is up`() {
        mod("create", "shaft" to "Shaft")
        server.serve(site(mapOf("create" to line("shaft", "Shaft", "축"))))
        TestScan.asked.clear()
        val first = start()
        assertEquals("{\"shaft\":\"축\"}", first.lines("create"))
        assertEquals(emptyList(), TestScan.asked)
        first.gameIsUp()
        waitFor { first.english("create") != null }
        assertEquals("{\"moru.create.00000000000000aa\":\"In create.jar\"}", first.english("create"))
        assertEquals("{\"shaft\":\"축\"}", first.lines("create"))
        assertEquals(listOf("create.jar"), TestScan.asked)

        mod("other", "thing" to "Thing")
        val second = start()
        assertNotNull(second.lines("create"))
        assertEquals("{\"moru.create.00000000000000aa\":\"In create.jar\"}", second.english("create"))
        second.gameIsUp()
        waitFor { second.english("other") != null }
        assertEquals(listOf("create.jar", "other.jar"), TestScan.asked)
        end()

        TestScan.asked.clear()
        for (file in folder.resolve("${About.ID}/code").toFile().listFiles()!!) file.renameTo(File(file.parentFile, file.name.ofAnotherBuild()))
        start().gameIsUp()
        waitFor { TestScan.asked.size == 2 }
    }

    @Test
    fun `what is written in our own code is none of the modpack's`() {
        mod("create", "shaft" to "Shaft")
        mod(About.ID, "button" to "Button")
        server.serve(site(mapOf("create" to line("shaft", "Shaft", "축"))))
        val supply = start()
        supply.gameIsUp()
        waitFor { supply.english("create") != null }
        assertNull(supply.english(About.ID))
    }

    @Test
    fun `what is turned off stays off, and what others have written beside it stays too`() {
        folder.put("${About.ID}/settings.json", """{"format":1,"off":["another"],"launcher":{"a":1}}""")
        val first = start()
        assertTrue(first.isOn(Switch.QUESTS))
        assertFalse(first.isOn("another"))
        assertFalse(first.isOn(Switch.LOGOS), "nobody notices anything who has not asked for it")
        first.turn(Switch.QUESTS, false)
        first.turn(Switch.LOGOS, true)
        assertFalse(first.isOn(Switch.QUESTS))

        val second = start()
        assertFalse(second.isOn(Switch.QUESTS))
        assertTrue(second.isOn(Switch.LOGOS))
        second.turn(Switch.QUESTS, true)
        assertEquals(
            """{"format":1,"off":["another"],"launcher":{"a":1},"on":["logos"]}""",
            String(Files.readAllBytes(folder.resolve("${About.ID}/settings.json"))),
        )
    }

    @Test
    fun `without ours there is what the mods say themselves, and all of it comes back`() {
        folder.put("mods/create.jar", zip(
            "assets/create/lang/en_us.json" to """{"shaft":"Shaft","cog":"Cog"}""", "assets/create/lang/ko_kr.json" to "{\n\"shaft\": \"샤프트\"\n\"cog\": \"톱니\"\n}",
            "assets/create/patchouli_books/guide/en_us/entries/start.json" to """{"name":"Start"}""",
        ))
        val page = "patchouli_books/guide/ko_kr/entries/start.json"
        val pictures = """"pictures":{"textures/title.png":[{"of":"${"a".repeat(64)}","coarse":false,"pieces":[{"box":[1,2,3,4],"text":"철"}]}]}"""
        val quests = "\"shown\":{\"${SourceHash.hex("Welcome")}\":\"환영해요\"}"
        val made = gzip("""{"mods":{"create":{"lang":{"shaft":[["축",null,1]],"cog":[["기어"]]},"pages":{"$page":"{\"name\":\"시작\"}"},$pictures}},$quests}""")
        launcher("\"first\":[${said(folder.put("made.json.gz", made))}]")
        folder.put("${About.ID}/settings.json", """{"format":1,"off":["moru"]}""")
        val supply = start()
        supply.gameIsUp()
        waitFor { supply.overview?.isWhole == true }
        val without = assertNotNull(supply.pack)
        assertNotNull(supply.english("create"))
        assertNull(supply.lines("create"))
        val itself = Json.read(assertNotNull(supply.lines("${About.ID}.create")))
        assertEquals<Any?>(mapOf("shaft" to "샤프트", "cog" to "톱니"), itself, "the game cannot read the mod's file")
        assertTrue("filter" in String(without.open("pack.mcmeta").use { it.readBytes() }))
        assertFalse(without.has("assets/create/$page"))
        assertEquals(emptyMap(), without.pictures)
        assertEquals(emptySet(), supply.pictureKinds)
        assertEquals("{\"${Join.OFF}\":\"off\"}", supply.lines("${About.ID}-off"))
        assertEquals(Notices.Notice.THERE, supply.notices.due(), "or he would never know that he can turn them on")

        val changes = ArrayList<String>()
        supply.whenChanged { changes += "texts" }
        supply.whenBooksChanged { changes += "books" }
        supply.whenTurned { changes += "pictures" }
        supply.turn(Switch.MORU, true)
        assertEquals(listOf("texts", "books", "pictures"), changes)
        val with = assertNotNull(supply.pack)
        assertEquals(without.namespaces, with.namespaces, "the game asks only once")
        assertEquals(without.english, with.english)
        assertEquals("{\"shaft\":\"축\"}", supply.lines("create"))
        assertEquals<Any?>(mapOf("shaft" to "축", "cog" to "톱니"), Json.read(assertNotNull(supply.lines("${About.ID}.create"))))
        assertTrue(with.has("assets/create/$page"))
        assertEquals(setOf("create:textures/title.png"), with.pictures.keys)
        assertEquals(setOf(PictureKind.GUIDE, PictureKind.MENU), supply.pictureKinds)
        assertNull(supply.lines("${About.ID}-off"))

        supply.turn(Switch.MORU, false)
        assertNull(supply.lines("create"))
        assertEquals("""{"format":1,"off":["moru"]}""", String(Files.readAllBytes(folder.resolve("${About.ID}/settings.json"))))
    }

    @Test
    fun `Korean is typed where somebody speaks it, until he says something himself`() {
        fun supply() = Supply(Game(Loader.FORGE, "1.20.1", folder, log), server.address, 1)
        assertTrue(supply().isOn(Switch.TYPING))
        aGermanComputer()
        val korean = supply()
        assertFalse(korean.isOn(Switch.TYPING))
        korean.settle("ko_kr")
        assertTrue(korean.isOn(Switch.TYPING))
        korean.turn(Switch.TYPING, false)
        assertFalse(korean.isOn(Switch.TYPING))

        val german = supply()
        german.turn(Switch.TYPING, true)
        german.typingKey = 345
        assertTrue(supply().isOn(Switch.TYPING))
        assertEquals(345, supply().typingKey)
        german.typingKey = 0
        assertEquals("""{"format":1,"on":["typing"],"off":[]}""", String(Files.readAllBytes(folder.resolve("${About.ID}/settings.json"))))
    }

    @Test
    fun `how names are shown is kept`() {
        val first = start()
        assertEquals(NameStyle.ALONE, first.names)
        val turned = CountDownLatch(1)
        first.whenTurned { turned.countDown() }
        first.names = NameStyle.BESIDE
        assertEquals(0, turned.count)
        assertEquals(NameStyle.BESIDE, start().names)
        first.names = NameStyle.ALONE
        assertEquals("""{"format":1}""", String(Files.readAllBytes(folder.resolve("${About.ID}/settings.json"))))
        folder.put("${About.ID}/settings.json", """{"format":1,"names":"in red"}""")
        assertEquals(NameStyle.ALONE, start().names)
    }

    @Test
    fun `pictures are turned off by what they are for`() {
        val supply = start()
        assertEquals(setOf(PictureKind.GUIDE, PictureKind.MENU), supply.pictureKinds)
        supply.turn(Switch.LOGOS, true)
        supply.turn(Switch.MENU_PICTURES, false)
        assertEquals(setOf(PictureKind.GUIDE, PictureKind.LOGO), supply.pictureKinds)
        supply.turn(Switch.PICTURES, false)
        assertEquals(emptySet(), supply.pictureKinds)
    }

    @Test
    fun `once the game has started somebody counts all there is to read`() {
        folder.put(
            "mods/create.jar",
            zip("assets/create/lang/en_us.json" to """{"shaft":"Shaft","wheel":"Wheel"}""", "assets/create/patchouli_books/b/en_us/a.json" to "First\nSecond"),
        )
        val files = mapOf("create" to line("shaft", "Shaft", "축"))
        server.serve(site(files))
        val first = start()
        assertNotNull(first.lines("create"))
        val before = assertNotNull(first.overview)
        assertEquals("false 2 1", before.run { "$isWhole $lines $ours" })
        first.gameIsUp()
        waitFor { first.overview!!.isWhole }
        // Two in the language file, one in code and two in the book.
        assertEquals("5 1", first.overview!!.run { "$lines $ours" })
        assertEquals("누구", first.overview!!.parts.single().by?.author)
        end()

        assertEquals("true 5 1", start().overview!!.run { "$isWhole $lines $ours" })
        end()
        later()
        server.serve(site(mapOf("create" to line("wheel", "Wheel", "바퀴").replace("}}", ",\"shaft\":[[\"축\",null]]}}").replace("]]}}", "]]}}"))))
        val next = start()
        next.gameIsUp()
        waitFor { next.overview!!.run { isWhole && ours == 2 } }
        assertEquals(5, next.overview!!.lines)
    }

    @Test
    fun `a saved language file is noticed`() {
        val file = folder.put("resourcepacks/mine/assets/create/lang/ko_kr.json", "{}")
        val supply = start()
        val changed = CountDownLatch(1)
        supply.whenChanged { changed.countDown() }
        supply.gameIsUp()
        waitFor(8_000) { log.lines.any { it.startsWith("0 texts") } || TestScan.asked.isNotEmpty() || Thread.getAllStackTraces().values.any { stack -> stack.any { it.className.endsWith("Saves") } } }
        Files.write(file, "{\"shaft\":\"축\"}".toByteArray())
        assertTrue(changed.await(5, TimeUnit.SECONDS))
    }

    @Test
    fun `a file that is saved in several goes is noticed when the last one is over`() {
        val file = folder.put("ko_kr.json", "0")
        var looks = 0
        val saves = Saves {
            if (++looks in 2..4) folder.put("ko_kr.json", "0".repeat(looks))
            listOf(file)
        }
        assertEquals(setOf(file), saves.await(10_000))
        assertEquals(5, looks)
    }

    @Test
    fun `what a launcher has goes before the site's, also when it changes while the game runs`() {
        mod("create", "shaft" to "Shaft", "cog" to "Cog")
        server.serve(site(mapOf("create" to "{\"lang\":{\"shaft\":[[\"축\"]],\"cog\":[[\"톱니\"]]}}")))
        val fixed = folder.put("elsewhere/fixed.json.gz", modpack(line("shaft", "Shaft", "고친 축")))
        launcher("\"first\":[\"nowhere\",7,${said(fixed)}]")
        val supply = start()
        assertEquals(mapOf("shaft" to "고친 축", "cog" to "톱니"), Json.read(supply.lines("create")!!))

        supply.gameIsUp()
        waitFor { Thread.getAllStackTraces().values.any { stack -> stack.any { it.className.endsWith("Saves") && it.methodName == "await" } } }
        Files.write(fixed, modpack(line("cog", "Cog", "고친 톱니")))
        val after = mapOf("shaft" to "축", "cog" to "고친 톱니")
        waitFor { Json.read(supply.lines("create")!!) == after }
        assertEquals(after, Json.read(start().lines("create")!!))
    }

    @Test
    fun `a network that comes late brings the translations all the same`() {
        mod("create", "shaft" to "Shaft")
        server.answer = { exchange, _ -> exchange.close() }
        val supply = start(1_500)
        assertNull(supply.lines("create"))
        supply.gameIsUp()
        // By then all that was asked at the start is over. The question after the title comes a second later, and gets no answer either.
        Thread.sleep(4_000)
        fun refused() = log.lines.count { it.startsWith("the site has no answer") }
        val before = refused()
        waitFor(30_000) { refused() > before }
        server.serve(site(mapOf("create" to line("shaft", "Shaft", "축"))))
        waitFor(30_000) { supply.lines("create") == "{\"shaft\":\"축\"}" }
    }

    @Test
    fun `what a launcher saves while the game starts is there too`() {
        mod("create", "shaft" to "Shaft")
        server.serve(site(mapOf("create" to line("shaft", "Shaft", "축"))))
        val fixed = folder.put("elsewhere/fixed.json.gz", modpack(line("shaft", "Shaft", "고친 축")))
        launcher("\"first\":[${said(fixed)}]")
        val supply = start()
        assertEquals("{\"shaft\":\"고친 축\"}", supply.lines("create"))
        Files.write(fixed, modpack(line("shaft", "Shaft", "또 고친 축")))
        supply.gameIsUp()
        waitFor { supply.lines("create") == "{\"shaft\":\"또 고친 축\"}" }
    }

    @Test
    fun `a launcher's translation is on without a site`() {
        mod("create", "shaft" to "Shaft")
        server.close()
        launcher("\"first\":[${said(folder.put("made.json.gz", modpack(line("shaft", "Shaft", "축"))))}]")
        assertEquals("{\"shaft\":\"축\"}", start().lines("create"))
    }

    @Test
    fun `a translation of the mod itself takes nothing away from the others`() {
        mod("create", "shaft" to "Shaft", "cog" to "Cog")
        mod(About.ID, "switch" to "Switch")
        val ours = line("switch", "Switch", "바꾸기")
        val pack = gzip("{\"mods\":{\"create\":${line("shaft", "Shaft", "축")},\"${About.ID}\":$ours},\"shown\":{\"${SourceHash.hex("Welcome")}\":\"환영해요\"}}")
        launcher("\"first\":[${said(folder.put("made.json.gz", pack))}]")
        server.serve(site(mapOf("create" to line("cog", "Cog", "톱니"), About.ID to ours)))
        val supply = start()
        assertEquals(mapOf("shaft" to "축", "cog" to "톱니"), Json.read(supply.lines("create")!!))
        assertEquals("{\"${Join.SHOWN}${SourceHash.hex("Welcome")}\":\"환영해요\"}", supply.lines(About.ID))
    }

    @Test
    fun `what a launcher has fetched is not fetched again, unless it is damaged`() {
        mod("create", "shaft" to "Shaft")
        mod("other", "thing" to "Thing")
        val site = site(mapOf("create" to line("shaft", "Shaft", "축"), "other" to line("thing", "Thing", "것")))
        server.serve(site)
        val (whole, damaged) = site.keys.filter { it.startsWith("files/") }
        folder.put("shared/${whole.removePrefix("files/")}", site.getValue(whole))
        folder.put("shared/${damaged.removePrefix("files/")}", "damaged")
        launcher("\"files\":${said(folder.resolve("shared"))}")
        val supply = start()
        assertEquals("{\"shaft\":\"축\"}", supply.lines("create"))
        assertEquals("{\"thing\":\"것\"}", supply.lines("other"))
        assertEquals(listOf(damaged), server.asked.filter { it.startsWith("files/") })
        assertEquals("damaged", String(Files.readAllBytes(folder.resolve("shared/${damaged.removePrefix("files/")}"))))
    }

    @Test
    fun `the language is what a launcher wants, and the player's after that`() {
        launcher("\"language\":\"ja_jp\"")
        val first = start()
        assertEquals("ja_jp", first.settle("de_de"), "the game may read its options more than once")
        first.remember("en_us")
        assertEquals("en_us", start().settle("en_us"))
        launcher("\"language\":\"zh_cn\"")
        assertEquals("zh_cn", start().settle("en_us"))
        launcher("\"language\":\"../..\"")
        assertEquals("zh_cn", start().settle("en_us"))
        folder.put("${About.ID}/launcher.json", "{")
        assertEquals("zh_cn", start().settle("en_us"))
    }

    private fun launcher(wishes: String) = folder.put("${About.ID}/launcher.json", "{\"format\":1,$wishes}")

    private fun said(path: Path) = "\"${path.toString().replace('\\', '/')}\""

    private fun Supply.english(name: String) = pack?.let { pack ->
        val path = "assets/$name/lang/en_us.json"
        if (pack.has(path)) String(pack.open(path).use { it.readBytes() }, Charsets.UTF_8) else null
    }

    private fun waitFor(millis: Long = 10_000, what: () -> Boolean) {
        val until = Deadline.after(millis)
        while (!what()) {
            assertTrue(until.left > 0, "nothing came of it: ${log.lines}")
            Thread.sleep(20)
        }
    }

    @Test
    fun `where nothing can be written the translations are on all the same`() {
        mod("create", "shaft" to "Shaft")
        server.serve(site(mapOf("create" to line("shaft", "Shaft", "축"))))
        folder.put(About.ID, "a file where the folder should be")
        assertEquals("{\"shaft\":\"축\"}", start().lines("create"))
        assertEquals(1, log.lines.count { it.startsWith("cannot keep anything") })
    }

    @Test
    fun `nonsense from the site is nothing`() {
        mod("create", "shaft" to "Shaft")
        for (index in listOf("no gzip".toByteArray(), gzip("no JSON"), gzip("[]"), gzip("{\"format\":2}"), gzip("{\"format\":1,\"files\":{\"create\":[\"../../x\",3]}}"))) {
            server.serve(mapOf("1.20.1/forge/ko_kr.json.gz" to index))
            Files.deleteIfExists(folder.resolve("${About.ID}/state.json"))
            assertNull(start().lines("create"))
        }
        server.serve(emptyMap())
        Files.deleteIfExists(folder.resolve("${About.ID}/state.json"))
        assertNull(start().lines("create"))
    }

    @Test
    fun `a modpack is known by its quests and goes first`() {
        mod("create", "shaft" to "Shaft", "cog" to "Cog", "gear" to "Gear")
        folder.put(
            "config/ftbquests/quests/chapters/one.snbt",
            "{\n\tid: \"0A\"\n\tquests: [{\n\t\tid: \"0B\"\n\t\ttitle: \"First Steps\"\n\t}]\n}",
        )
        val best = modpack(line("shaft", "Shaft", "팩의 축"), ",\"quests\":{\"quest.0B.title\":[[\"첫걸음\"]]}")
        val second = modpack("{\"lang\":{\"shaft\":[[\"둘째의 축\"]],\"cog\":[[\"둘째의 톱니\"]]}}", ",\"shown\":{\"00000000000000ff\":\"글\"}")
        val other = modpack(line("shaft", "Shaft", "남의 축"))
        val modpacks = modpacks(
            other to "\"marks\":[\"0A\",\"FE\",\"FF\"]",
            second to "\"marks\":[\"0A\",\"FF\"]",
            best to "\"marks\":[\"0A\",\"0B\",\"FF\"]",
        )
        val mods = mapOf("create" to "{\"lang\":{\"shaft\":[[\"축\"]],\"cog\":[[\"톱니\"]],\"gear\":[[\"기어\"]]}}")
        server.serve(site(mods, modpacks) + listOf(best, second, other).associateBy { "files/${sha256(it)}.json.gz" })

        val supply = start()
        assertEquals("{\"shaft\":\"팩의 축\",\"cog\":\"둘째의 톱니\",\"gear\":\"기어\"}", supply.lines("create"))
        assertEquals(
            "{\"moru.shown.${SourceHash.hex("First Steps")}\":\"첫걸음\",\"moru.shown.00000000000000ff\":\"글\"}",
            supply.lines(About.ID),
        )
    }

    @Test
    fun `a small modpack made from this one does not go before it`() {
        mod("create", "shaft" to "Shaft")
        folder.put(
            "config/ftbquests/quests/chapters/one.snbt",
            "{\n\tid: \"0A\"\n\tquests: [{\n\t\tid: \"0B\"\n\t\ttitle: \"First Steps\"\n\t} {\n\t\tid: \"0C\"\n\t\ttitle: \"Far Away\"\n\t}]\n}",
        )
        val small = modpack(line("shaft", "Shaft", "작은 팩의 축"), ",\"quests\":{\"quest.0B.title\":[[\"첫 발\"]]}")
        val whole = modpack(line("shaft", "Shaft", "축"), ",\"quests\":{\"quest.0B.title\":[[\"첫걸음\"]],\"quest.0C.title\":[[\"머나먼 곳\"]]}")
        // One of the quests that the whole one is known by is gone since it was translated.
        val modpacks = modpacks(small to "\"marks\":[\"0A\",\"0B\"]", whole to "\"marks\":[\"0A\",\"0B\",\"0C\",\"FF\"]")
        server.serve(site(emptyMap(), modpacks) + listOf(small, whole).associateBy { "files/${sha256(it)}.json.gz" })

        val supply = start()
        assertEquals("{\"shaft\":\"축\"}", supply.lines("create"))
        assertEquals("첫걸음", supply.pack!!.lines("assets/${About.ID}/lang/ko_kr.json")["moru.shown.${SourceHash.hex("First Steps")}"])
    }

    @Test
    fun `a modpack made from another one gets its own translation first`() {
        mod("create", "shaft" to "Shaft", "cog" to "Cog")
        // All quests are still those of the whole one.
        folder.put("config/ftbquests/quests/chapters/one.snbt", "{\n\tid: \"0A\"\n}")
        folder.put("minecraftinstance.json", "{\"installedAddons\":[{\"name\":\"Whole Pack\"}],\"name\":\"My pack\"}")
        val whole = modpack("{\"lang\":{\"shaft\":[[\"큰 팩의 축\"]],\"cog\":[[\"큰 팩의 톱니\"]]}}")
        val own = modpack("{\"lang\":{\"shaft\":[[\"내 축\"]]}}")
        fun known(file: ByteArray, by: Int) = "{\"file\":[\"${sha256(file)}\",${file.size},[$by]],\"marks\":[\"0A\"]}"
        val packs = "[[\"a\",\"Whole Pack\",\"누구\",\"hand\"],[\"b\",\"My Pack\",null,\"model\"]]"
        val index = "{\"format\":1,\"files\":{},\"modpacks\":[${known(whole, 0)},${known(own, 1)}],\"packs\":$packs}"
        server.serve(mapOf("1.20.1/forge/ko_kr.json.gz" to gzip(index)) + listOf(whole, own).associateBy { "files/${sha256(it)}.json.gz" })

        assertEquals("{\"shaft\":\"내 축\",\"cog\":\"큰 팩의 톱니\"}", start().lines("create"))
    }

    @Test
    fun `a modpack without quests is known by its mods and goes after one known by its quests`() {
        mod("create", "shaft" to "Shaft", "cog" to "Cog", "gear" to "Gear")
        mod("rare", "name" to "Rare")
        mod("rarer", "name" to "Rarer")
        folder.put("config/ftbquests/quests/chapters/one.snbt", "{\n\tid: \"0A\"\n\tquests: [{\n\t\tid: \"0B\"\n\t}]\n}")
        val byQuests = modpack("{\"lang\":{\"shaft\":[[\"퀘스트로 안 축\"]]}}")
        val byMods = modpack("{\"lang\":{\"shaft\":[[\"모드로 안 축\"]],\"cog\":[[\"모드로 안 톱니\"]]}}")
        val other = modpack("{\"lang\":{\"gear\":[[\"남의 기어\"]]}}")
        val modpacks = modpacks(
            other to "\"marks\":[],\"mods\":[\"rare\",\"rarer\",\"gone\"]",
            byMods to "\"marks\":[\"FE\",\"FF\"],\"mods\":[\"create\",\"rare\",\"rarer\",\"gone\"]",
            byQuests to "\"marks\":[\"0A\",\"FF\"]",
        )
        server.serve(site(emptyMap(), modpacks) + listOf(byQuests, byMods, other).associateBy { "files/${sha256(it)}.json.gz" })

        assertEquals("{\"shaft\":\"퀘스트로 안 축\",\"cog\":\"모드로 안 톱니\"}", start().lines("create"))
    }

    @Test
    fun `the language is the computer's once, and then the person's`() {
        assertEquals("ko_kr", start().settle("en_us"))
        end()
        // A launcher has put the modpack's options back.
        assertEquals("ko_kr", start().settle("en_us"))
        end()
        val chosen = start()
        chosen.remember("en_us")
        end()
        assertEquals("en_us", start().settle("en_us"))
        end()
        assertEquals("ja_jp", start().settle("ja_jp"))
    }

    @Test
    fun `a game in another language stays in it`() {
        aGermanComputer()
        assertEquals("en_us", start().settle("en_us"))
        assertEquals("fr_fr", start().settle("fr_fr"))
    }

    @Test
    fun `the pictures of a modpack come with it, also those that belong to no mod`() {
        mod("create", "shaft" to "Shaft")
        fun recipe(of: String, text: String) = """{"of":"${of.repeat(64)}","coarse":false,"pieces":[{"box":[1,2,3,4],"text":"$text"}]}"""
        fun pictures(vararg recipes: String) = """"pictures":{"textures/title.png":[${recipes.joinToString(",")}]}"""
        val ofModpack = gzip("{\"mods\":{\"create\":{${pictures(recipe("a", "모드팩"))}},\"atm\":{${pictures(recipe("b", "제목"))}},\"gone\":{\"lang\":{}}}}")
        server.serve(
            site(
                mapOf("create" to "{${pictures(recipe("a", "모드"), recipe("c", "다른 버전"))}}"),
                modpacks(ofModpack to "\"mods\":[\"create\"]"),
            ) + ("files/${sha256(ofModpack)}.json.gz" to ofModpack),
        )
        val supply = start()
        supply.await()
        val pictures = supply.pack!!.pictures
        assertEquals(setOf("create:textures/title.png", "atm:textures/title.png"), pictures.keys)
        assertEquals(listOf(recipe("a", "모드팩"), recipe("c", "다른 버전")), pictures.getValue("create:textures/title.png").map { it.json })
    }
}
