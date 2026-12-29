package gg.moru.mangchi.ui

import java.awt.Font
import java.awt.font.FontRenderContext
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import javax.imageio.ImageIO
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** The same rectangles as the game, drawn on a PNG. AWT never enters the mod. */
internal class Paper(private val across: Int, private val down: Int, private val scale: Float) : Canvas {
    private val sheet = IntArray(Canvas.SHEET * Canvas.SHEET)
    private val pixels = FloatArray(across * down * 3)
    private val background = IntArray(across * down)
    data class Writing(val text: String, val x: Float, val y: Float, val color: Int)
    var where = Canvas.Place.PAUSE
    var drawn: List<Spot> = emptyList()
    val writing = ArrayList<Writing>()
    var isHeld = false
    var isClosed = false
    var copied = ""
    var quads = 0
    var gameLines = 0
    val texts = ArrayList<String>()
    private val font = System.getenv("MANGCHI_GAME_FONT")?.let { Font.createFont(Font.TRUETYPE_FONT, File(it)).deriveFont(9f) } ?: Font("Dialog", Font.PLAIN, 9)
    private val context = FontRenderContext(null, false, false)

    fun background(file: File?) {
        if (file == null) { background.fill(0x292B27); return }
        val image = BufferedImage(across, down, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.drawImage(ImageIO.read(file), 0, 0, across, down, null)
        graphics.dispose()
        image.getRGB(0, 0, across, down, background, 0, across)
    }

    fun clear() {
        for (i in background.indices) {
            pixels[3 * i] = (background[i] shr 16 and 255).toFloat()
            pixels[3 * i + 1] = (background[i] shr 8 and 255).toFloat()
            pixels[3 * i + 2] = (background[i] and 255).toFloat()
        }
        quads = 0
        gameLines = 0
        texts.clear()
        writing.clear()
    }

    override fun place() = where
    override fun pixelsAcross() = across
    override fun pixelsDown() = down
    override fun gameScale() = scale
    override fun spots() = drawn
    override fun hold(isHeld: Boolean) { this.isHeld = isHeld }
    override fun clipboard() = copied
    override fun clipboard(text: String) { copied = text }
    override fun close() { isClosed = true }
    override fun chooseLanguage() = Unit

    override fun refresh(colors: IntArray, left: Int, top: Int, right: Int, bottom: Int) {
        for (y in top until bottom) System.arraycopy(colors, y * Canvas.SHEET + left, sheet, y * Canvas.SHEET + left, right - left)
    }

    override fun paint(places: FloatArray, colors: IntArray, count: Int) {
        quads += count
        for (i in 0 until count) quad(places, i * 8, colors[i])
    }

    override fun shade(places: FloatArray, color: Int, count: Int) {
        quads += count
        for (i in 0 until count) quad(places, i * 8, color)
    }

    private fun quad(p: FloatArray, at: Int, color: Int) {
        val x0 = p[at]; val y0 = p[at + 1]; val x1 = p[at + 2]; val y1 = p[at + 3]
        val left = ceil(x0 - 0.5f).toInt().coerceAtLeast(0)
        val top = ceil(y0 - 0.5f).toInt().coerceAtLeast(0)
        val right = min(across, ceil(x1 - 0.5f).toInt())
        val bottom = min(down, ceil(y1 - 0.5f).toInt())
        for (y in top until bottom) for (x in left until right) {
            val u = (p[at + 4] + (x + 0.5f - x0) / (x1 - x0) * (p[at + 6] - p[at + 4])) * Canvas.SHEET - 0.5f
            val v = (p[at + 5] + (y + 0.5f - y0) / (y1 - y0) * (p[at + 7] - p[at + 5])) * Canvas.SHEET - 0.5f
            val ui = floor(u).toInt(); val vi = floor(v).toInt()
            val fu = u - ui; val fv = v - vi
            var alpha = 0f; var red = 0f; var green = 0f; var blue = 0f
            for (k in 0..3) {
                val weight = (if (k and 1 == 0) 1 - fu else fu) * (if (k and 2 == 0) 1 - fv else fv)
                if (weight < 0.0001f) continue
                val pixel = sheet[Math.floorMod(vi + (k shr 1), Canvas.SHEET) * Canvas.SHEET + Math.floorMod(ui + (k and 1), Canvas.SHEET)]
                alpha += weight * (pixel ushr 24)
                red += weight * (pixel shr 16 and 255)
                green += weight * (pixel shr 8 and 255)
                blue += weight * (pixel and 255)
            }
            val a = alpha * (color ushr 24) / 65025f
            val index = 3 * (y * across + x)
            pixels[index] += a * (red * (color shr 16 and 255) / 255f - pixels[index])
            pixels[index + 1] += a * (green * (color shr 8 and 255) / 255f - pixels[index + 1])
            pixels[index + 2] += a * (blue * (color and 255) / 255f - pixels[index + 2])
        }
    }

    override fun gameTextWidth(line: String) = ceil(font.getStringBounds(line, context).width).toFloat()
    override fun gameText(line: String, x: Float, y: Float, scale: Float, color: Int, left: Int, top: Int, right: Int, bottom: Int) {
        writing += Writing(line, x, y, color)
        gameLines++
        texts += line
        val width = gameTextWidth(line).toInt() + 2
        val image = BufferedImage(width, 14, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        graphics.font = font
        graphics.color = java.awt.Color.WHITE
        graphics.drawString(line, 0, 9)
        graphics.dispose()
        val unit = scale.roundToInt().coerceAtLeast(1)
        for (py in 0 until 14 * unit) for (px in 0 until width * unit) {
            if (image.getRGB(px / unit, py / unit) ushr 24 < 128) continue
            val xx = x.roundToInt() + px
            val yy = y.roundToInt() - 2 * unit + py
            if (xx < left || xx >= right || yy < top || yy >= bottom || xx < 0 || yy < 0 || xx >= across || yy >= down) continue
            val a = (color ushr 24) / 255f
            val index = 3 * (yy * across + xx)
            for (channel in 0..2) pixels[index + channel] += a * ((color shr (16 - channel * 8) and 255) - pixels[index + channel])
        }
    }

    override fun read(file: ByteArray): Pixels {
        val image = ImageIO.read(ByteArrayInputStream(file)) ?: throw IOException("not an image")
        return Pixels(image.width, image.height, image.getRGB(0, 0, image.width, image.height, null, 0, image.width))
    }

    fun save(file: File) {
        val image = BufferedImage(across, down, BufferedImage.TYPE_INT_RGB)
        for (i in background.indices) image.setRGB(i % across, i / across,
            (pixels[3 * i].roundToInt() shl 16) or (pixels[3 * i + 1].roundToInt() shl 8) or pixels[3 * i + 2].roundToInt())
        ImageIO.write(image, "png", file)
    }
}
