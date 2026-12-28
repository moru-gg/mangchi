package gg.moru.mangchi.ui

import kotlin.math.abs
import kotlin.math.max

/**
 * Tells letters and logos from what lies behind them. A letter has two colours that meet in one step and stay the same
 * along it; leaves and stones change with every pixel, and a sky or a blurred picture has no steps.
 */
internal object Sharp {
    /** How far apart two colours have to be for a step, of 255. Many a pack writes its small print darkly on dark. */
    private const val STEP = 32
    /** How far a colour may change along one. */
    private const val SAME = 6

    /**
     * @param from the first column of [pixels] that counts
     * @param until the first that no longer does
     * @param scale how many of these are one of the game's own pixels
     * @return how long all such edges are together, in the game's own pixels
     */
    fun edges(pixels: Pixels, from: Int, until: Int, scale: Int): Int {
        val shortest = max(3, 2 * scale + 1)
        val across = pixels.width
        var length = 0
        for (x in from until until - 1) length += along(pixels.colors, x, across, pixels.height, 1, shortest)
        for (y in 0 until pixels.height - 1) length += along(pixels.colors, y * across + from, 1, until - from, across, shortest)
        return length / scale
    }

    /** One line of pixels against the next one, which is [beside] it, from [first] on in steps of [next]. */
    private fun along(colors: IntArray, first: Int, next: Int, count: Int, beside: Int, shortest: Int): Int {
        var length = 0
        var run = 0
        var at = first
        for (i in 0 until count) {
            val isStep = differ(colors[at], colors[at + beside]) >= STEP
            val goesOn = run > 0 && isStep && differ(colors[at], colors[at - next]) <= SAME &&
                differ(colors[at + beside], colors[at + beside - next]) <= SAME
            if (goesOn) run++ else {
                if (run >= shortest) length += run
                run = if (isStep) 1 else 0
            }
            at += next
        }
        return if (run >= shortest) length + run else length
    }

    private fun differ(one: Int, other: Int) = max(
        abs((one shr 16 and 255) - (other shr 16 and 255)),
        max(abs((one shr 8 and 255) - (other shr 8 and 255)), abs((one and 255) - (other and 255))),
    )
}
