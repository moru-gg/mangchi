package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Switch
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import org.junit.jupiter.api.io.TempDir
import kotlin.test.Test

class MoruPictures {
    @TempDir
    lateinit var folder: Path

    @Test
    fun `draw the global switch on and off`() {
        val destination = System.getenv("MANGCHI_PICTURES")?.let(::File) ?: return
        Files.createDirectories(destination.toPath())
        val faces = Typefaces.load()
        val sizes = listOf(1280 to 720, 1920 to 1080).flatMap { (width, height) ->
            (2..4).map { scale -> Triple(width, height, scale) }
        }
        TranslatorFixture(folder).use { fixture ->
            for (language in listOf("ko_kr", "en_us")) {
                val words = Words.of(language)
                val sheet = BufferedImage(1920, 360 * sizes.size, BufferedImage.TYPE_INT_RGB)
                val graphics = sheet.createGraphics()
                for ((row, size) in sizes.withIndex()) {
                    val (width, height, scale) = size
                    val paper = Paper(width, height, scale.toFloat())
                    paper.background(null)
                    val key = KeyChoice(object : Hotkey {
                        override fun name() = "F6"
                        override fun other(): String? = null
                        override fun change(key: Int) = Unit
                    })
                    fun picture(name: String, page: Page, column: Int) {
                        val stage = Stage(faces, words, key, KeyChoice(TypingKey(fixture.supply, words)), page) {}
                        put(stage, "openedAt", 0L)
                        paper.clear()
                        stage.frame(paper, -1f, -1f)
                        val file = File(destination, "$name-$language-${width}x$height-scale$scale.png")
                        paper.save(file)
                        graphics.drawImage(ImageIO.read(file), column * 640, row * 360, 640, 360, null)
                        stage.closed()
                    }
                    fun settings() = Preferences(fixture.supply, words, key, KeyChoice(TypingKey(fixture.supply, words)), null,
                        {}, {}, {}, {}, capable = true)
                    fixture.supply.turn(Switch.MORU, true)
                    picture("settings-on", settings(), 0)
                    fixture.supply.turn(Switch.MORU, false)
                    picture("settings-off", settings(), 1)
                    picture("home-off", Home(moruShown(fixture, words), {}, {}, {}), 2)
                }
                graphics.dispose()
                ImageIO.write(sheet, "png", File(destination, "moru-switch-$language.png"))
            }
        }
    }
}
