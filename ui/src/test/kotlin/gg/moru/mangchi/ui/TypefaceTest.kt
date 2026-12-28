package gg.moru.mangchi.ui

import java.awt.Font
import java.awt.RenderingHints
import java.awt.font.FontRenderContext
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TypefaceTest {
    private fun file(name: String) = TypefaceTest::class.java.getResourceAsStream(name)!!.use { it.readBytes() }

    /** Java draws the same file with FreeType. */
    @Test
    fun `every letter looks as it does elsewhere`() {
        System.setProperty("java.awt.headless", "true")
        for (name in listOf("all-400.ttf", "common-600.ttf")) {
            val ours = Typeface(file(name))
            val theirs = Font.createFont(Font.TRUETYPE_FONT, file(name).inputStream()).deriveFont(40f)
            val plain = FontRenderContext(null, RenderingHints.VALUE_TEXT_ANTIALIAS_ON, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
            val scale = 40f / ours.unitsPerEm
            var letters = 0
            var worst = 0.0
            var worstLetter = 0
            for (letter in 0x20..0xFFFF) {
                val glyph = ours.glyph(letter)
                val vector by lazy { theirs.createGlyphVector(plain, charArrayOf(letter.toChar())) }
                if (glyph == 0) {
                    // Of what is never seen Java says that it can show it.
                    val isSeen = letter.toChar().isLetterOrDigit()
                    if (isSeen) assertTrue(!theirs.canDisplay(letter.toChar()), "no ${letter.toString(16)}")
                    continue
                }
                letters++
                assertEquals(vector.getGlyphMetrics(0).advanceX, ours.advance(glyph) * scale, 0.05f, letter.toString(16))
                val box = ours.box(glyph) ?: continue
                val left = floor(box[0] * scale).toInt()
                val top = floor(-box[3] * scale).toInt()
                val raster = Raster(ceil(box[2] * scale).toInt() - left, ceil(-box[1] * scale).toInt() - top)
                ours.draw(glyph, raster, scale, -left.toFloat(), -top.toFloat())
                val pixels = IntArray(raster.width * raster.height)
                raster.into(pixels, 0, raster.width)

                val image = BufferedImage(raster.width, raster.height, BufferedImage.TYPE_INT_ARGB)
                image.createGraphics().apply {
                    setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                    setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
                    fill(vector.getOutline(-left.toFloat(), -top.toFloat()))
                }
                var off = 0L
                for (y in 0 until raster.height) for (x in 0 until raster.width) {
                    off += abs((pixels[y * raster.width + x] ushr 24) - (image.getRGB(x, y) ushr 24))
                }
                val mean = off / 255.0 / pixels.size
                if (mean > worst) {
                    worst = mean
                    worstLetter = letter
                }
            }
            println("$name: $letters letters, the worst is ${worstLetter.toString(16)}, off by ${"%.4f".format(worst)} a pixel")
            // Java rounds edges to an eighth of a pixel, and a thin bar is nearly all edge.
            assertTrue(worst < 0.04, "${worstLetter.toString(16)} is off by $worst")
        }
    }
}
