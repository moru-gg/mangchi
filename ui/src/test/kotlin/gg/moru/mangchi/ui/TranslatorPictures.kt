package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Font
import gg.moru.mangchi.core.FontChoice
import gg.moru.mangchi.core.FontReader
import gg.moru.mangchi.core.Saved
import gg.moru.mangchi.core.Switch
import gg.moru.mangchi.core.TextRows
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.io.TempDir
import kotlin.test.Test
import kotlin.test.assertTrue

/** Opt in with MANGCHI_PICTURES; ordinary test runs neither make nor compare pictures. */
class TranslatorPictures {
    @TempDir
    lateinit var folder: Path

    @Test
    fun `draw the translator pages without a game`() {
        val destination = System.getenv("MANGCHI_PICTURES")?.let(::File) ?: return
        Files.createDirectories(destination.toPath())
        val fixture = TranslatorFixture(folder)
        val faces = Typefaces.load()
        val made = ArrayList<File>()
        val fontList = listOf(
            Font("Pretendard", listOf(400, 600, 700), true), Font("맑은 고딕", listOf(400, 700), true),
            Font("Apple SD Gothic Neo", listOf(400, 600), true), Font("Georgia", listOf(400, 700), false),
        )
        fixture.edits.put(listOf(fixture.entries[5]), "나뭇잎 망토")
        val saved = fixture.edits.save("Copper Workshop")
        fixture.edits.put(listOf(fixture.entries[6]), "첫 걸음을 내디뎌요")
        val rows = fixture.result.join()
        val sizes = listOf(Triple(1920, 1080, 3), Triple(854, 480, 2), Triple(1920, 1080, 2), Triple(1920, 1080, 4), Triple(854, 480, 3), Triple(854, 480, 4), Triple(1280, 720, 3))
        val background = System.getenv("MANGCHI_BACKGROUND")?.let(::File)
        for (language in listOf("ko_kr", "en_us")) {
            val words = Words.of(language)
            for ((across, down, scale) in sizes) {
                val paper = Paper(across, down, scale.toFloat())
                paper.background(background)
                val primary = across == 1920 && scale == 3 || across == 854 && scale == 2
                val ending = if (language == "ko_kr" && primary) "$across${'x'}$down" else "$language-scale$scale-$across${'x'}$down"
                val key = KeyChoice(key())
                fun picture(name: String, page: Page, settle: Boolean = true) {
                    val stage = Stage(faces, words, null, KeyChoice(TypingKey(fixture.supply, words)), page, key) {}
                    put(stage, "openedAt", 0L)
                    if (settle) settle(page) { paper.clear(); stage.frame(paper, -1f, -1f) }
                    paper.clear()
                    stage.frame(paper, -1f, -1f)
                    val file = File(destination, "$name-$ending.png")
                    paper.save(file)
                    made += file
                    stage.closed()
                }
                fun settings(on: Boolean): Preferences {
                    fixture.supply.turn(Switch.TRANSLATOR, on)
                    put(fixture.supply, "fonts", fixture.fonts)
                    val page = Preferences(fixture.supply, words, null, KeyChoice(TypingKey(fixture.supply, words)), key, {}, {}, {}, {}, capable = true)
                    val groups = get<List<Any>>(page, "groups")
                    put(page, "led", groups.last())
                    val top = page.javaClass.getDeclaredMethod("top", Measures::class.java, Int::class.javaPrimitiveType).apply { isAccessible = true }
                    get<Scroll>(page, "at").at = top.invoke(page, Measures(across, down, scale), groups.lastIndex) as Float
                    return page
                }
                picture("settings-on", settings(true))
                if (primary && language == "ko_kr") picture("settings-first", settings(false))
                fun font(list: CompletableFuture<List<Font>>) = FontPage(fixture.fonts, words, {}, list)
                picture("font-first", font(CompletableFuture.completedFuture(fontList)))
                fun list(state: String): TextList {
                    val page = TextList(fixture.supply, fixture.translator, words, { true }, {}, {}, {})
                    val result = get<Later<TextRows>>(page, "read")
                    result.begin(CompletableFuture.completedFuture(rows)); result.take()
                    put(page, "knownRows", rows)
                    put(page, "editsTurn", fixture.edits.turn)
                    put(page, "wanted", 0); put(page, "searched", 0)
                    val foundRows = if (state == "empty" || state == "done") emptyList() else fixture.entries
                    val mods = fixture.entries.groupBy { it.mod }.map { (name, texts) -> nested(page, "Mod", name, texts.count { !it.isTranslated }) }
                    val found = nested(page, "Found", foundRows, mods, 1, intArrayOf(4), 3, emptyMap<String, Any>())
                    put(page, "shown", found)
                    put(page, "selected", 3)
                    if (foundRows.isNotEmpty()) get<TextEditor>(page, "editor").choose(fixture.entries[3], rows)
                    if (state == "busy") { put(page, "shown", null); result.begin(CompletableFuture()) }
                    if (state == "error") { result.begin(failed()); result.take() }
                    if (state == "done") {
                        val type = page.javaClass.declaredClasses.first { it.simpleName == "Filter" }
                        put(page, "filter", type.enumConstants.first { it.toString() == "UNTRANSLATED" })
                    }
                    return page
                }
                picture("list-first", list("first"), false)
                fun saves(state: String): Saves {
                    val page = Saves(fixture.supply, fixture.translator, fixture.folder, "Copper Workshop", words, { true }) {}
                    val read = get<Later<Any>>(page, "read")
                    val values = if (state == "empty") emptyList<Saved>() else listOf(saved)
                    read.begin(CompletableFuture.completedFuture(nested(page, "Result", values, null, null, if (state == "done") words.loaded else null)))
                    if (state == "busy") read.begin(CompletableFuture())
                    if (state == "error") read.begin(failed())
                    return page
                }
                picture("save-first", saves("first"))
                fun edit(state: String) {
                    val mode = EditMode(faces, fixture.supply, words, fixture.translator, key(), Runnable {}, Runnable {})
                    val unit = Measures(across, down, scale).unit.toFloat()
                    paper.drawn = if (state == "empty") emptyList() else listOf(
                        Spot("화로 설정 연결기", 12 * unit, 80 * unit, 170 * unit, 90 * unit, 1),
                        Spot("매 틱 20 FE 소비", 12 * unit, 94 * unit, 170 * unit, 104 * unit, 1),
                    )
                    val read = get<Later<TextRows>>(mode, "rows")
                    read.begin(if (state == "busy") CompletableFuture() else if (state == "error") failed() else CompletableFuture.completedFuture(rows))
                    val isCard = state in listOf("editing", "tokens", "applied")
                    if (isCard) {
                        val chosen = if (state == "tokens") fixture.entries[7] else fixture.entries[3]
                        put(mode, "picked", paper.drawn.last())
                        put(mode, "bounds", paper.drawn.last())
                        put(mode, "candidates", listOf(chosen))
                        get<TextEditor>(mode, "editor").choose(chosen, rows)
                    }
                    paper.clear()
                    if (paper.drawn.isNotEmpty()) {
                        val painter = Painter(faces)
                        painter.begin(paper)
                        painter.panel(9 * unit, 77 * unit, 165 * unit, 32 * unit, unit.toInt(), Color.GAME)
                        painter.border(9 * unit, 77 * unit, 165 * unit, 32 * unit, unit.toInt(), unit, Color.GAME_LINE)
                        for (spot in paper.drawn) painter.asInGame(spot.text, spot.left, spot.top, spot.right - spot.left, unit, Color.TEXT)
                        painter.end()
                    }
                    mode.frame(paper, if (state == "hover") 20 * unit else -1f, if (state == "hover") 85 * unit else -1f)
                    val file = File(destination, "edit-$state-$ending.png")
                    paper.save(file)
                    made += file
                    mode.closed()
                    paper.drawn = emptyList()
                }
                edit("editing")
                if (primary && language == "ko_kr") {
                    fixture.fonts.use(FontChoice("Georgia"))
                    picture("font-korean", font(CompletableFuture.completedFuture(fontList)))
                    fixture.fonts.load(scale, FontReader.STB)
                    picture("font-missing", font(CompletableFuture.completedFuture(fontList)))
                    fixture.fonts.use(null)
                    picture("font-busy", font(CompletableFuture()), false)
                    picture("font-empty", font(CompletableFuture.completedFuture(emptyList())))
                    picture("font-error", font(failed()))
                    for (state in listOf("busy", "empty", "error", "done")) picture("list-$state", list(state), false)
                    for (state in listOf("busy", "empty", "error", "done")) picture("save-$state", saves(state), state != "busy")
                    for (state in listOf("first", "hover", "tokens", "busy", "empty", "error")) edit(state)
                }
            }
        }
        fixture.close()
        System.getenv("MANGCHI_DESIGNS")?.let { compare(made, File(it), destination) }
        assertTrue(File(destination, "font-first-854x480.png").isFile)
    }

    private fun compare(made: List<File>, designs: File, destination: File) {
        val small = made.filter { it.name.endsWith("-854x480.png") && "-scale" !in it.name }
        for ((family, files) in small.groupBy { it.name.substringBefore('-') }) {
            val pairs = files.filter { File(designs, it.name).isFile }
            if (pairs.isEmpty()) continue
            val sheet = BufferedImage(854, 240 * pairs.size, BufferedImage.TYPE_INT_RGB)
            val graphics = sheet.createGraphics()
            for ((i, built) in pairs.withIndex()) {
                val reference = ImageIO.read(File(designs, built.name))
                val actual = ImageIO.read(built)
                graphics.drawImage(reference, 0, 240 * i, 427, 240, null)
                graphics.drawImage(actual, 427, 240 * i, 427, 240, null)
            }
            graphics.dispose()
            ImageIO.write(sheet, "png", File(destination, "compare-$family.png"))
        }
    }

    private fun key() = object : Hotkey {
        override fun name() = "F8"
        override fun other(): String? = null
        override fun change(key: Int) = Unit
    }

    private fun <T> failed(): CompletableFuture<T> = CompletableFuture<T>().apply { completeExceptionally(IOException("unreadable fixture")) }

    private fun nested(of: Any, name: String, vararg args: Any?): Any {
        val type = of.javaClass.declaredClasses.first { it.simpleName == name }
        return type.declaredConstructors.first { it.parameterCount == args.size }.apply { isAccessible = true }.newInstance(*args)
    }

    private fun settle(page: Page, frame: () -> Unit) {
        repeat(3) {
            frame()
            for (field in page.javaClass.declaredFields) {
                field.isAccessible = true
                val later = field.get(page) as? Later<*> ?: continue
                if (field.name == "login") continue
                val future = get<CompletableFuture<*>?>(later, "future") ?: continue
                if (!future.isDone) future.get(2, TimeUnit.SECONDS)
            }
        }
    }
}
