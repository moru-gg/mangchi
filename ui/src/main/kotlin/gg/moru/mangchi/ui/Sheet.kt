package gg.moru.mangchi.ui

import gg.moru.mangchi.ui.Canvas.SHEET
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** The picture everything is painted from. What is not on it yet comes onto it when it is first asked for. */
internal class Sheet {
    /** A place on it, from 0 to 1, and how large it is in pixels. */
    class Picture(left: Int, top: Int, val width: Int, val height: Int) {
        val left = left / SHEET.toFloat()
        val top = top / SHEET.toFloat()
        val right = (left + width) / SHEET.toFloat()
        val bottom = (top + height) / SHEET.toFloat()
    }

    private val colors = IntArray(SHEET * SHEET)
    private var nextX = 0
    private var shelf = 0
    private var nextShelf = 0
    private var changedFrom = SHEET
    private var changedTo = 0

    /** Something found no place. A new sheet has room, as most of this one is not on the screen any more. */
    var isFull = false
        private set

    private val corners = HashMap<Int, Picture?>()
    private val sizes = ArrayList<Letters>()
    private val images = HashMap<Image, Picture?>()

    /** A plain pixel, taken from the middle of nine so that nothing beside it shines in. */
    val plain: Picture = add(3, 3) { at -> for (y in 0..2) colors.fill(-1, at + y * SHEET, at + y * SHEET + 3) }!!
        .let { Picture((it.left * SHEET).toInt() + 1, (it.top * SHEET).toInt() + 1, 1, 1) }

    fun letters(typeface: Typeface, pixels: Float): Letters =
        sizes.firstOrNull { it.typeface === typeface && it.pixels == pixels }
            ?: Letters(typeface, pixels, this).also { sizes.add(it) }

    /** The upper left quarter of a disc, or of a ring as [thick] as that. */
    fun corner(radius: Int, thick: Int = 0): Picture? = corners.getOrPut(radius * 0x10000 + thick) {
        val raster = Raster(radius, radius)
        val r = radius.toFloat()
        quarter(raster, r, r, 1)
        if (thick > 0) quarter(raster, r, r - thick, -1)
        add(raster)
    }

    /** From below to the right, with the middle of the circle in the lower right corner. */
    private fun quarter(raster: Raster, middle: Float, radius: Float, direction: Int) {
        // Two curves with one point beside the arc each: off by less than a thousandth of the radius.
        val near = middle - radius
        val tangent = radius * 0.41421f
        val half = radius * 0.70711f
        if (direction > 0) {
            raster.curve(near, middle, near, middle - tangent, middle - half, middle - half)
            raster.curve(middle - half, middle - half, middle - tangent, near, middle, near)
            raster.line(middle, near, middle, middle)
        } else {
            raster.line(middle, middle, middle, near)
            raster.curve(middle, near, middle - tangent, near, middle - half, middle - half)
            raster.curve(middle - half, middle - half, near, middle - tangent, near, middle)
        }
    }

    /** The upper left part of a panel's shadow: from nothing to all of it over twice [soft] pixels. */
    fun softCorner(radius: Int, soft: Int): Picture? = corners.getOrPut(-(radius * 0x10000 + soft)) {
        val side = radius + 2 * soft
        add(side, side) { at ->
            for (y in 0 until side) for (x in 0 until side) {
                // How far inside the panel's edge this is, less than 0 being outside.
                val dx = side - x - 0.5f
                val dy = side - y - 0.5f
                val inside = side - soft - if (dx > soft && dy > soft) soft + hypot(dx - soft, dy - soft) else max(dx, dy)
                val t = ((inside + soft) / (2 * soft)).coerceIn(0f, 1f)
                colors[at + y * SHEET + x] = ((t * t * (3 - 2 * t) * 255 + 0.5f).toInt() shl 24) or 0xFFFFFF
            }
        }
    }

    fun picture(of: Image): Picture? = images.getOrPut(of) {
        add(of.size, of.size) { at ->
            for (y in 0 until of.size) of.colors.copyInto(colors, at + y * SHEET, y * of.size, (y + 1) * of.size)
        }
    }

    fun add(raster: Raster): Picture? = add(raster.width, raster.height) { raster.into(colors, it, SHEET) }

    private inline fun add(width: Int, height: Int, draw: (at: Int) -> Unit): Picture? {
        // One free pixel around each, because a picture between two pixels takes from both.
        if (nextX + width + 1 > SHEET) {
            nextX = 0
            shelf = nextShelf
        }
        if (width + 1 > SHEET || shelf + height + 1 > SHEET) {
            isFull = true
            return null
        }
        val picture = Picture(nextX, shelf, width, height)
        draw(shelf * SHEET + nextX)
        nextX += width + 1
        nextShelf = max(nextShelf, shelf + height + 1)
        changedFrom = min(changedFrom, shelf)
        changedTo = max(changedTo, shelf + height)
        return picture
    }

    fun refresh(canvas: Canvas) {
        if (changedFrom < changedTo) {
            canvas.refresh(colors, 0, changedFrom, SHEET, changedTo)
            changedFrom = SHEET
            changedTo = 0
        }
    }
}

/** The letters of a font in one size. */
internal class Letters(val typeface: Typeface, val pixels: Float, private val sheet: Sheet) {
    /** [left] and [top] go from the letter's origin to its picture. */
    class Letter(val picture: Sheet.Picture?, val left: Int, val top: Int)

    private val scale = pixels / typeface.unitsPerEm
    private val known = arrayOfNulls<Letter>(typeface.size)

    fun advance(glyph: Int): Float = typeface.advance(glyph) * scale

    fun of(glyph: Int): Letter = known[glyph] ?: draw(glyph).also { known[glyph] = it }

    private fun draw(glyph: Int): Letter {
        val box = typeface.box(glyph) ?: return Letter(null, 0, 0)
        val left = floor(box[0] * scale)
        val top = floor(-box[3] * scale)
        val right = ceil(box[2] * scale)
        val bottom = ceil(-box[1] * scale)
        val raster = Raster(right - left, bottom - top)
        typeface.draw(glyph, raster, scale, -left.toFloat(), -top.toFloat())
        return Letter(sheet.add(raster), left, top)
    }

    private fun floor(value: Float) = kotlin.math.floor(value).toInt()

    private fun ceil(value: Float) = kotlin.math.ceil(value).toInt()
}
