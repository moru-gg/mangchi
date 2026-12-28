package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Game
import gg.moru.mangchi.core.GameTexts
import gg.moru.mangchi.core.Loader
import gg.moru.mangchi.core.Log
import gg.moru.mangchi.core.Supply
import gg.moru.mangchi.core.Switch
import gg.moru.mangchi.core.TextRows
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import org.junit.jupiter.api.io.TempDir
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TranslatorOffTest {
    @TempDir
    lateinit var folder: Path

    private object Quiet : Log {
        override fun info(message: String) = Unit
        override fun warn(message: String, cause: Throwable) = Unit
    }

    @Test
    fun `opening the list while off never looks at game texts or creates edits`() {
        val game = Game(Loader.FORGE, "1.20.1", folder, Quiet)
        val supply = Supply(game)
        var reads = 0
        supply.texts = object : GameTexts {
            override fun rows(): CompletableFuture<TextRows> { reads++; throw AssertionError("off") }
            override fun asked(isInTooltip: Boolean) = throw AssertionError("off")
        }
        assertFalse(supply.isOn(Switch.TRANSLATOR))
        assertNull(Pages.texts(Typefaces.load(), supply, game, null, null, Runnable {}))
        assertEquals(0, reads)
        assertFalse(Files.exists(folder.resolve("mangchi/edits")))
    }

    @Test
    fun `the settings remove every translator route again when switched off`() {
        val game = Game(Loader.FORGE, "1.20.1", folder, Quiet)
        val supply = Supply(game)
        val words = Words.of("ko_kr")
        val key = KeyChoice(object : Hotkey {
            override fun name() = "F8"
            override fun other(): String? = null
            override fun change(key: Int) = Unit
        })
        val page = Preferences(supply, words, null, KeyChoice(TypingKey(supply, words)), key, {}, {}, {}, {}, capable = true)
        val faces = gameFaces()
        val canvas = Paper(854, 1600, 2f)
        val controls = Controls(Painter(faces), Mouse(), Keyboard()).apply { m = Measures(854, 1600, 2) }
        fun draw(): List<String> {
            canvas.clear()
            controls.painter.begin(canvas)
            page.content(controls, 0f, 0f, 854f, 1600f)
            controls.painter.end()
            return canvas.texts.toList()
        }
        val labels = listOf(words.editKey, words.textList, words.saves)
        val first = draw()
        assertTrue(labels.none { it in first })
        supply.turn(Switch.TRANSLATOR, true)
        val enabled = draw()
        assertTrue(labels.all { it in enabled })
        supply.turn(Switch.TRANSLATOR, false)
        val disabled = draw()
        assertTrue(labels.none { it in disabled })
        assertFalse(Files.exists(folder.resolve("mangchi/edits")))
        controls.pictures.close()
    }

    @Test
    fun `a page already open becomes unreachable when its switch is off`() {
        val words = Words.of("ko_kr")
        val game = Game(Loader.FORGE, "1.20.1", folder, Quiet)
        val supply = Supply(game)
        var isOn = true
        var painted = 0
        val page = object : Page() {
            override val isAvailable get() = isOn
            override fun width(m: Measures) = m.small
            override fun height(m: Measures) = m.px(60)
            override fun content(c: Controls, x: Float, y: Float, width: Float, height: Float) { painted++ }
        }
        val stage = Stage(Typefaces.load(), words, null, KeyChoice(TypingKey(supply, words)), page) {}
        val canvas = Paper(854, 480, 2f)
        isOn = false
        stage.key(Key.ENTER.code, false, false, false)
        stage.frame(canvas, 0f, 0f)
        assertEquals(0, painted)
        assertEquals(true, canvas.isClosed)
        stage.closed()
    }
}
