package gg.moru.mangchi.ui

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** A picture as large as it is shown, with round corners. */
internal class Image(val size: Int, val colors: IntArray)

/** Reads pictures beside the game, and has them once they are there. */
internal class Pictures(private val read: (ByteArray) -> Pixels) {
    private val worker = Executors.newSingleThreadExecutor { work -> Thread(work, "mangchi pictures").apply { isDaemon = true } }
    private val images = ConcurrentHashMap<Pair<Any, Int>, Any>()

    /**
     * @param of what the picture is known by
     * @param file reads the file; null when there is none
     * @return null while it is not there, and when there is none
     */
    fun get(of: Any, size: Int, radius: Int, file: () -> ByteArray?): Image? {
        val key = of to size
        val known = images.putIfAbsent(key, NOTHING)
        if (known == null) {
            worker.execute {
                // Whatever is wrong with a picture, letters take its place.
                try {
                    file()?.let { images[key] = fit(read(it), size, radius) }
                } catch (unreadable: Exception) {
                    return@execute
                }
            }
        }
        return known as? Image
    }

    fun close() {
        worker.shutdownNow()
    }

    internal companion object {
        private val NOTHING = Any()

        /** Every pixel has the mean of what lies below it, or lies between when there are more of them than before. */
        fun fit(picture: Pixels, size: Int, radius: Int): Image {
            val side = max(picture.width, picture.height)
            val step = side / size.toFloat()
            val reach = max(1f, step)
            val fromX = (picture.width - side) / 2f
            val fromY = (picture.height - side) / 2f
            val colors = IntArray(size * size)
            for (y in 0 until size) for (x in 0 until size) {
                val left = fromX + (x + 0.5f) * step - reach / 2
                val top = fromY + (y + 0.5f) * step - reach / 2
                colors[y * size + x] = mean(picture, left, top, reach, inside(x, y, size, radius))
            }
            return Image(size, colors)
        }

        private fun mean(picture: Pixels, left: Float, top: Float, reach: Float, presence: Float): Int {
            var alpha = 0f
            var red = 0f
            var green = 0f
            var blue = 0f
            for (y in max(0, kotlin.math.floor(top).toInt()) until min(picture.height, ceil(top + reach).toInt())) {
                val tall = min(top + reach, y + 1f) - max(top, y.toFloat())
                for (x in max(0, kotlin.math.floor(left).toInt()) until min(picture.width, ceil(left + reach).toInt())) {
                    val color = picture.colors[y * picture.width + x]
                    val part = tall * (min(left + reach, x + 1f) - max(left, x.toFloat())) * (color ushr 24)
                    alpha += part
                    red += part * (color shr 16 and 0xFF)
                    green += part * (color shr 8 and 0xFF)
                    blue += part * (color and 0xFF)
                }
            }
            if (alpha == 0f) return 0
            fun part(sum: Float) = (sum / alpha + 0.5f).toInt()
            val there = (alpha / (reach * reach) * presence + 0.5f).toInt()
            return (there shl 24) or (part(red) shl 16) or (part(green) shl 8) or part(blue)
        }

        /** How much of a pixel is inside of the round corners. */
        private fun inside(x: Int, y: Int, size: Int, radius: Int): Float {
            val dx = max(0f, max(radius - x - 0.5f, x + 0.5f - (size - radius)))
            val dy = max(0f, max(radius - y - 0.5f, y + 0.5f - (size - radius)))
            return if (dx == 0f || dy == 0f) 1f else (radius - kotlin.math.hypot(dx, dy) + 0.5f).coerceIn(0f, 1f)
        }
    }
}
