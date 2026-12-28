package gg.moru.mangchi.scan

import gg.moru.mangchi.core.Drawn
import gg.moru.mangchi.core.Painter
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.ServiceLoader
import javax.imageio.ImageIO
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir

/** With the library itself, where `natives.sh` has built the one for this computer. */
class NativePainterTest {
    @TempDir
    lateinit var folder: Path

    private val painter = ServiceLoader.load(Painter::class.java).single()

    /** A white bar on black, where a word would be. */
    private val picture = ByteArrayOutputStream().also {
        val image = BufferedImage(200, 60, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        graphics.color = Color.BLACK
        graphics.fillRect(0, 0, 200, 60)
        graphics.color = Color.WHITE
        graphics.fillRect(40, 20, 120, 20)
        ImageIO.write(image, "png", it)
    }.toByteArray()

    private fun recipe(of: ByteArray): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(of).joinToString("") { "%02x".format(it) }
        return """{"of":"$hash","pieces":[{"box":[200,333,800,667],"color":"#ffffff","was":"xxxxx","text":"기본"}]}"""
    }

    @BeforeTest
    fun isBuilt() {
        val name = Library.nameFor(System.getProperty("os.name"), System.getProperty("os.arch"))
        assumeTrue(Library::class.java.getResource("natives/$name") != null, "there is no $name")
        painter.load(folder)
        assertNotNull(painter.version)
    }

    @Test
    fun `fonts that are not here are asked for by their hashes`() {
        val fonts = assertIs<Drawn.Fonts>(painter.draw("ko_kr", picture, recipe(picture), folder.resolve("fonts"))).hashes
        assertTrue(fonts.isNotEmpty() && fonts.all { Regex("[0-9a-f]{64}").matches(it) }, "$fonts")
    }

    @Test
    fun `half a font counts as none`() {
        val fonts = folder.resolve("fonts")
        val first = assertIs<Drawn.Fonts>(painter.draw("ko_kr", picture, recipe(picture), fonts)).hashes
        Files.createDirectories(fonts)
        Files.write(fonts.resolve("${first[0]}.ttf"), ByteArray(100))
        assertEquals(first, assertIs<Drawn.Fonts>(painter.draw("ko_kr", picture, recipe(picture), fonts)).hashes)
    }

    @Test
    fun `another picture stays as it is, and so does one nobody can draw`() {
        val other = assertIs<Drawn.Not>(painter.draw("ko_kr", picture, recipe(ByteArray(3)), folder))
        assertEquals("this is another picture", other.reason)
        assertIs<Drawn.Not>(painter.draw("ko_kr", picture, "{}", folder))
    }
}
