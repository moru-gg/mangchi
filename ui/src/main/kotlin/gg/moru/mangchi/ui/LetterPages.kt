package gg.moru.mangchi.ui

import gg.moru.mangchi.core.GameFont
import java.awt.image.BufferedImage
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * The letters of a font as the game has its own until 1.12: pictures of 256, sixteen in a row, each in a square of its own. A letter
 * has eight of the game's pixels there from top to bottom, and no more, so the font is at most as large as that allows.
 */
class LetterPages(font: GameFont) {
    private val face = Typeface(font.file)
    private val scale = font.oversample
    private val square = (ROOM * scale).toInt()

    /** Pixels from left to right in one picture, and from top to bottom. */
    val side = COUNT * square

    /** Of one unit of the font, in the game's pixels, as the next. */
    private val size: Float

    /** What the letters stand on, from the top of their square. */
    private val line: Float

    init {
        val boxes = TALLEST.mapNotNull { face.box(face.glyph(it.code)) }
        val top = boxes.maxOfOrNull { it[TOP] } ?: face.ascent
        val bottom = -min(0, boxes.minOfOrNull { it[BOTTOM] } ?: 0)
        size = min(font.size / face.unitsPerEm, ROOM.toFloat() / (top + bottom))
        val lowest = min(LINE + font.shift, ROOM - bottom * size)
        line = Math.round(max(lowest, top * size) * scale) / scale
    }

    /** One letter in its square. */
    private inner class Letter(val glyph: Int, box: IntArray) {
        /** Smaller than the others where it would not have room: a capital letter with something above it. */
        val size = min(min(fit(box[TOP], line), fit(-box[BOTTOM], ROOM - line)), fit(box[RIGHT] - box[LEFT], ROOM.toFloat()))
        private val wide = (box[RIGHT] - box[LEFT]) * size
        private val advance = face.advance(glyph) * size

        /** The game leaves one pixel free behind every letter. */
        val width = max(ceil(wide - ALMOST).toInt(), Math.round(advance) - 1).coerceIn(1, ROOM)

        /** Where its square's left border is on its own scale. As much is free on both sides as the font has it, as far as that goes. */
        val left: Float

        init {
            val before = box[LEFT] * size
            val after = advance - before - wide
            val free = width + 1 - wide
            val share = if (before + after <= 0) 0.5f else (before / (before + after)).coerceIn(0f, 1f)
            val at = Math.round((free * share).coerceIn(0f, max(0f, width - wide)) * scale) / scale
            left = min(at, max(0f, width - wide)) - before
        }
    }

    /** As large as all of the font, or smaller when so many units need more room than there is. */
    private fun fit(units: Int, room: Float) = if (units * size <= room) size else room / units

    private fun letter(letter: Int): Letter? {
        val glyph = face.glyph(letter)
        return if (glyph == 0) null else face.box(glyph)?.let { Letter(glyph, it) }
    }

    /** How many of the game's pixels of its square a letter takes; 0 for one that the font doesn't have. */
    fun width(letter: Int): Int = letter(letter)?.width ?: 0

    /**
     * How opaque each pixel is of one picture.
     *
     * @param letters the 256 in it
     * @param own the game's own picture of them, for those the font doesn't have; null when it has none
     * @return null when the font has none of them
     */
    fun draw(letters: IntArray, own: BufferedImage?): ByteArray? {
        val placed = letters.map(::letter)
        if (placed.all { it == null }) return null
        val raster = Raster(side, side)
        for ((i, letter) in placed.withIndex()) if (letter != null) {
            val x = i % COUNT * square + letter.left * scale
            face.draw(letter.glyph, raster, letter.size * scale, x, (i / COUNT * ROOM + line) * scale)
        }
        val colors = IntArray(side * side)
        raster.into(colors, 0, side)
        val picture = ByteArray(colors.size) { i -> (colors[i] ushr 24).let { if (it < FAINT) 0 else it }.toByte() }
        if (own != null) for ((i, letter) in placed.withIndex()) if (letter == null) copy(own, i % COUNT, i / COUNT, picture)
        return picture
    }

    private fun copy(own: BufferedImage, column: Int, row: Int, into: ByteArray) {
        for (y in row * square until (row + 1) * square) {
            for (x in column * square until (column + 1) * square) {
                into[y * side + x] = (own.getRGB(x * own.width / side, y * own.height / side) ushr 24).toByte()
            }
        }
    }

    private companion object {
        /** In a row, and in a column. */
        const val COUNT = 16

        /** A letter's square, in the game's pixels, and where its own letters stand in it. */
        const val ROOM = 8
        const val LINE = 7f
        const val ALMOST = 0.02f

        /** The game draws many texts without anything between opaque and nothing. */
        const val FAINT = 110

        /** What all others are no higher and no deeper than, but for what stands on capital letters. */
        const val TALLEST = "Hbdfl()[]gjpqy가뷁한힣国鬱あ"
        const val LEFT = 0
        const val BOTTOM = 1
        const val RIGHT = 2
        const val TOP = 3
    }
}
