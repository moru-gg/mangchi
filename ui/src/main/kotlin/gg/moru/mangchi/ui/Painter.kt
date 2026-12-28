package gg.moru.mangchi.ui

import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/** Paints a frame: everything goes into one list of rectangles, and that to the game at once. */
internal class Painter(private val faces: Typefaces) {
    private var places = FloatArray(8 * 512)
    private var colors = IntArray(512)
    private var count = 0
    private var sheet = Sheet()
    lateinit var canvas: Canvas
        private set

    /** What is painted from now on is as much there as this says. */
    var presence = 1f

    /** Nothing is painted outside of these. */
    private var left = 0f
    private var top = 0f
    private var right = 0f
    private var bottom = 0f

    fun begin(canvas: Canvas) {
        this.canvas = canvas
        // What is on the screen now has room on a new one.
        if (sheet.isFull) sheet = Sheet()
        presence = 1f
        cut(0f, 0f, canvas.pixelsAcross().toFloat(), canvas.pixelsDown().toFloat())
    }

    fun end() {
        sheet.refresh(canvas)
        if (count > 0) canvas.paint(places, colors, count)
        count = 0
    }

    /** Nothing of what [content] paints is seen outside of this place, nor of the one that is around it. */
    inline fun within(x: Float, y: Float, width: Float, height: Float, content: () -> Unit) {
        val before = floatArrayOf(left, top, right, bottom)
        cut(max(left, x), max(top, y), min(right, x + width), min(bottom, y + height))
        content()
        cut(before[0], before[1], before[2], before[3])
    }

    /** [content] is as much there as this says, on top of what [presence] does. */
    inline fun faded(by: Float, content: () -> Unit) {
        val before = presence
        presence *= by
        content()
        presence = before
    }

    private fun cut(left: Float, top: Float, right: Float, bottom: Float) {
        this.left = left
        this.top = top
        this.right = right
        this.bottom = bottom
    }

    /** Whether a place can be seen here. */
    fun isInside(x: Float, y: Float) = x >= left && x < right && y >= top && y < bottom

    fun fill(x: Float, y: Float, width: Float, height: Float, color: Int) = put(sheet.plain, x, y, width, height, color)

    /** With round corners; those that [square] names are not. */
    fun panel(x: Float, y: Float, width: Float, height: Float, radius: Int, color: Int, square: Square = Square.NONE) {
        val r = min(radius, (min(width, height) / 2).toInt())
        val picture = if (r > 0) sheet.corner(r) else null
        if (picture == null) return fill(x, y, width, height, color)
        val above = if (square == Square.ABOVE) 0f else r.toFloat()
        val below = if (square == Square.BELOW) 0f else r.toFloat()
        if (above > 0) upperCorners(picture, x, y, width, color)
        if (below > 0) lowerCorners(picture, x, y + height, width, color)
        fill(x + r, y, width - 2 * r, above, color)
        fill(x, y + above, width, height - above - below, color)
        fill(x + r, y + height - below, width - 2 * r, below, color)
    }

    enum class Square { NONE, ABOVE, BELOW }

    /** A line along the inside of a panel. */
    fun border(x: Float, y: Float, width: Float, height: Float, radius: Int, thick: Float, color: Int, above: Int = color) {
        val r = max(thick.toInt(), min(radius, (min(width, height) / 2).toInt()))
        val picture = sheet.corner(r, thick.toInt()) ?: return
        upperCorners(picture, x, y, width, above)
        lowerCorners(picture, x, y + height, width, color)
        fill(x + r, y, width - 2 * r, thick, above)
        fill(x + r, y + height - thick, width - 2 * r, thick, color)
        fill(x, y + r, thick, height - 2 * r, color)
        fill(x + width - thick, y + r, thick, height - 2 * r, color)
    }

    /** Fades out over [soft] pixels around a panel of that size. */
    fun shadow(x: Float, y: Float, width: Float, height: Float, radius: Int, soft: Int, color: Int) {
        val picture = sheet.softCorner(radius, soft) ?: return
        end()
        val size = picture.width.toFloat()
        val from = x - soft
        val above = y - soft
        val wide = width + 2 * soft
        val high = height + 2 * soft
        upperCorners(picture, from, above, wide, color)
        lowerCorners(picture, from, above + high, wide, color)
        // The last line of the corner goes on along each edge.
        val end = picture.right - 0.5f / Canvas.SHEET
        val low = picture.bottom - 0.5f / Canvas.SHEET
        put(from + size, above, wide - 2 * size, size, end, picture.top, end, picture.bottom, color)
        put(from + size, above + high - size, wide - 2 * size, size, end, picture.bottom, end, picture.top, color)
        put(from, above + size, size, high - 2 * size, picture.left, low, picture.right, low, color)
        put(from + wide - size, above + size, size, high - 2 * size, picture.right, low, picture.left, low, color)
        if (count > 0) {
            sheet.refresh(canvas)
            canvas.shade(places, colors[0], count)
        }
        count = 0
    }

    private fun upperCorners(of: Sheet.Picture, x: Float, y: Float, width: Float, color: Int) {
        val size = of.width.toFloat()
        put(x, y, size, size, of.left, of.top, of.right, of.bottom, color)
        put(x + width - size, y, size, size, of.right, of.top, of.left, of.bottom, color)
    }

    private fun lowerCorners(of: Sheet.Picture, x: Float, bottom: Float, width: Float, color: Int) {
        val size = of.width.toFloat()
        put(x, bottom - size, size, size, of.left, of.bottom, of.right, of.top, color)
        put(x + width - size, bottom - size, size, size, of.right, of.bottom, of.left, of.top, color)
    }

    private fun put(picture: Sheet.Picture, x: Float, y: Float, width: Float, height: Float, color: Int) =
        put(x, y, width, height, picture.left, picture.top, picture.right, picture.bottom, color)

    private fun put(
        x: Float, y: Float, width: Float, height: Float, u0: Float, v0: Float, u1: Float, v1: Float, color: Int,
    ) {
        val fromX = max(x, left)
        val fromY = max(y, top)
        val toX = min(x + width, right)
        val toY = min(y + height, bottom)
        val alpha = there(color)
        if (fromX >= toX || fromY >= toY || alpha == 0) return
        if (count == colors.size) {
            places = places.copyOf(2 * places.size)
            colors = colors.copyOf(2 * colors.size)
        }
        val at = 8 * count
        val overX = (u1 - u0) / width
        val overY = (v1 - v0) / height
        places[at] = fromX
        places[at + 1] = fromY
        places[at + 2] = toX
        places[at + 3] = toY
        places[at + 4] = u0 + (fromX - x) * overX
        places[at + 5] = v0 + (fromY - y) * overY
        places[at + 6] = u0 + (toX - x) * overX
        places[at + 7] = v0 + (toY - y) * overY
        colors[count++] = (alpha shl 24) or (color and 0xFFFFFF)
    }

    private fun there(color: Int) = ((color ushr 24) * presence + 0.5f).toInt()

    fun picture(image: Image, x: Float, y: Float) {
        put(sheet.picture(image) ?: return, x, y, image.size.toFloat(), image.size.toFloat(), -1)
    }

    /** An icon in a square of [size]. */
    fun icon(icon: Icon, x: Float, y: Float, size: Float, color: Int) {
        val letters = sheet.letters(faces.regular, round(size))
        letter(letters, faces.regular.glyph(icon.letter), x, round(y) + round(size), color)
    }

    /**
     * A line of text, [y] being the top of the line and not of its letters. What our font does not have is in
     * the game's own.
     *
     * @return where it ends
     */
    fun text(text: String, x: Float, y: Float, style: Style, color: Int, isStrong: Boolean = false): Float {
        val baseline = round(y + baseline(style))
        return each(text, style.size, isStrong, x, { letters, glyph, at -> letter(letters, glyph, at, baseline, color) }) { part, at ->
            gameText(part, at, baseline, gameScale(style.size), color)
        }
    }

    /** From the top of a line to where its letters stand. The room above and below them is the same. */
    fun baseline(style: Style): Float {
        val face = faces.regular
        val scale = style.size / face.unitsPerEm
        return (style.line - (face.ascent + face.descent) * scale) / 2 + face.ascent * scale
    }

    fun width(text: String, style: Style, isStrong: Boolean = false): Float =
        each(text, style.size, isStrong, 0f, { _, _, _ -> }) { _, _ -> }

    /** The beginning of a text that fits into [width], with dots when that is not all. */
    fun fit(text: String, width: Float, style: Style, isStrong: Boolean = false): String {
        if (width <= 0f) return ""
        val room = width - width(DOTS, style, isStrong)
        var at = 0
        var end = 0
        var used = 0f
        while (at < text.length) {
            used += advance(text, at, style, isStrong)
            at += Character.charCount(text.codePointAt(at))
            if (used <= room) end = at
            if (used > width) return if (room < 0f) "" else text.substring(0, end).trimEnd() + DOTS
        }
        return text
    }

    /** Only the letters up to a line's end are measured, even for a very long text. */
    fun wrap(text: String, width: Float, style: Style, isStrong: Boolean = false): List<String> {
        if (text.isEmpty()) return listOf("")
        val lines = ArrayList<String>()
        var start = 0
        while (start < text.length) {
            var end = start
            var blank = -1
            var used = 0f
            while (end < text.length && text[end] != '\n') {
                val next = end + Character.charCount(text.codePointAt(end))
                val wide = advance(text, end, style, isStrong)
                if (used + wide > width && end > start) break
                used += wide
                if (text[end] == ' ') blank = end
                end = next
            }
            val cut = if (end < text.length && text[end] != '\n' && blank > start) blank else end
            lines += text.substring(start, cut).trimEnd()
            start = cut
            if (start < text.length && text[start] == '\n') start++
            else while (start < text.length && text[start] == ' ') start++
        }
        if (text.endsWith('\n')) lines += ""
        return lines
    }

    private fun advance(text: String, at: Int, style: Style, isStrong: Boolean): Float {
        val point = text.codePointAt(at)
        val face = faces.of(isStrong, point)
        return if (face != null) sheet.letters(face, style.size).advance(face.glyph(point))
        else canvas.gameTextWidth(text.substring(at, at + Character.charCount(point))) * gameScale(style.size)
    }

    private inline fun each(
        text: String, size: Float, isStrong: Boolean, x: Float,
        ours: (Letters, Int, Float) -> Unit, games: (String, Float) -> Unit,
    ): Float {
        var at = x
        var i = 0
        while (i < text.length) {
            val letter = text.codePointAt(i)
            val face = faces.of(isStrong, letter)
            if (face != null) {
                val letters = sheet.letters(face, size)
                val glyph = face.glyph(letter)
                ours(letters, glyph, at)
                at += letters.advance(glyph)
                i += Character.charCount(letter)
            } else {
                val from = i
                while (i < text.length && faces.of(isStrong, text.codePointAt(i)) == null) i += Character.charCount(text.codePointAt(i))
                val part = text.substring(from, i)
                games(part, at)
                at += canvas.gameTextWidth(part) * gameScale(size)
            }
        }
        return at
    }

    private fun letter(letters: Letters, glyph: Int, x: Float, baseline: Float, color: Int) {
        val letter = letters.of(glyph)
        val picture = letter.picture ?: return
        put(picture, round(x) + letter.left, baseline + letter.top, picture.width.toFloat(), picture.height.toFloat(), color)
    }

    /** The game's letters are eight of its pixels high, ours about as many as their size says. */
    private fun gameScale(size: Float) = max(1f, round(size / 8.5f))

    /** A line as it looks in the game itself, as much of it as there is room for; [y] is its upper edge. */
    fun asInGame(text: String, x: Float, y: Float, width: Float, scale: Float, color: Int) {
        var shown = text
        if (canvas.gameTextWidth(text) * scale > width) {
            var end = text.length
            while (end > 0 && canvas.gameTextWidth(text.substring(0, end) + DOTS) * scale > width) end = text.offsetByCodePoints(end, -1)
            shown = text.substring(0, end).trimEnd() + DOTS
        }
        if (shown.isNotEmpty()) gameText(shown, x, y + 7 * scale, scale, color)
    }

    /** Text as the game has it. Its letters stand on their seventh pixel. */
    private fun gameText(text: String, x: Float, baseline: Float, scale: Float, color: Int) {
        val alpha = there(color)
        // The game takes a color that is hardly there for one without that part, and paints it opaque.
        if (alpha < 4) return
        end()
        canvas.gameText(
            text, round(x), baseline - 7 * scale, scale, (alpha shl 24) or (color and 0xFFFFFF),
            left.toInt(), top.toInt(), right.toInt(), bottom.toInt(),
        )
    }

    private companion object {
        const val DOTS = "…"
    }
}
