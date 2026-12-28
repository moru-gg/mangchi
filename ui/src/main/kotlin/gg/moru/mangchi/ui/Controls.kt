package gg.moru.mangchi.ui

import gg.moru.mangchi.ui.Painter.Square
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/** Colors of a button: plain, and with the mouse over it. */
internal class Dress(val back: Int, val line: Int, val text: Int, val backOver: Int, val lineOver: Int, val textOver: Int) {
    companion object {
        val PLAIN = Dress(Color.SURFACE, Color.LINE, Color.TEXT_2, Color.SURFACE_2, Color.LINE_STRONG, Color.TEXT)
        val SAGE = Dress(Color.SAGE, Color.SAGE, Color.ON_SAGE, Color.SAGE_STRONG, Color.SAGE_STRONG, Color.ON_SAGE)
        val GOOD = Dress(Color.SAGE_SOFT, Color.SAGE_LINE, Color.SAGE, Color.SAGE_SOFT, Color.SAGE, Color.SAGE_STRONG)
        val BARE = Dress(0, 0, Color.TEXT_2, Color.SURFACE_2, Color.SURFACE_2, Color.TEXT)
        val CHIP = Dress(Color.SURFACE, Color.LINE_SOFT, Color.MUTED, Color.SURFACE, Color.LINE, Color.TEXT)
        val CHIP_ON = Dress(Color.CREAM_SOFT, Color.CREAM, Color.CREAM_STRONG, Color.CREAM_SOFT, Color.CREAM, Color.CREAM_STRONG)
    }
}

/** Where a list stands. */
internal class Scroll {
    var at = 0f

    /** Where the mouse has taken the bar, from its upper end; less than 0 when it has not. */
    var grip = -1f

    /** As far as it has to go for a row to be seen. */
    fun show(top: Float, height: Float, room: Float) {
        at = min(top, max(at, top + height - room))
    }
}

/** What the screens are put together from. Each paints itself and says what the mouse does to it. */
internal class Controls(val painter: Painter, val mouse: Mouse, val keys: Keyboard) {
    lateinit var m: Measures
    val pictures = Pictures { painter.canvas.read(it) }

    /** While something moves nothing can be hit. */
    var areFrozen = false

    /** What has to wait until this frame is painted, since there is no other after it. */
    var last: (() -> Unit)? = null

    fun isOver(x: Float, y: Float, width: Float, height: Float) =
        !areFrozen && painter.isInside(mouse.x, mouse.y) && mouse.isOver(x, y, width, height)

    fun isClicked(x: Float, y: Float, width: Float, height: Float) =
        isOver(x, y, width, height) && mouse.isClicking(x, y, width, height)

    private fun isHeld(x: Float, y: Float, width: Float, height: Float) =
        isOver(x, y, width, height) && mouse.isHolding(x, y, width, height)

    fun text(text: String, x: Float, y: Float, style: Style, color: Int, isStrong: Boolean = false) =
        painter.text(text, x, y, style, color, isStrong)

    fun textFromRight(text: String, right: Float, y: Float, style: Style, color: Int, isStrong: Boolean = false): Float {
        val x = right - painter.width(text, style, isStrong)
        painter.text(text, x, y, style, color, isStrong)
        return x
    }

    private fun iconSize(style: Style) = round(style.size * if (style === m.meta) 0.9f else 0.76f)

    fun buttonWidth(text: String, icon: Icon?, pad: Float, style: Style = m.meta): Float {
        val wide = painter.width(text, style, isStrong = true)
        val gap = if (icon != null && text.isNotEmpty()) m.px(2) else 0f
        return round(2 * m.px(pad) + wide + gap + if (icon == null) 0f else iconSize(style))
    }

    /** @return whether it is clicked */
    fun button(
        text: String, icon: Icon?, x: Float, y: Float, dress: Dress, pad: Float = 3f, height: Float = m.smallButton,
        style: Style = m.meta, isOn: Boolean = true, iconFirst: Boolean = true,
    ): Boolean {
        val width = buttonWidth(text, icon, pad, style)
        val isOver = isOn && isOver(x, y, width, height)
        val top = if (isOn && isHeld(x, y, width, height)) y + 1 else y
        painter.faded(if (isOn) 1f else 0.45f) {
            painter.panel(x, top, width, height, m.roundInside, if (isOver) dress.backOver else dress.back)
            painter.border(x, top, width, height, m.roundInside, m.line, if (isOver) dress.lineOver else dress.line)
            val color = if (isOver) dress.textOver else dress.text
            val size = iconSize(style)
            var at = x + m.px(pad)
            if (icon != null && iconFirst) {
                painter.icon(icon, at, top + middle(height, size), size, color)
                at += size + m.px(2)
            }
            at = text(text, at, top + middle(height, style.line), style, color, isStrong = true)
            if (icon != null && !iconFirst) painter.icon(icon, round(at + m.px(2)), top + middle(height, size), size, color)
        }
        return isOn && isClicked(x, y, width, height)
    }

    val tagHeight: Float get() = round(m.meta.size * 1.15f) + 2 * max(1f, m.px(0.8f))

    fun tagWidth(text: String) = round(painter.width(text, m.meta, isStrong = true)) + 2 * m.px(2.5f)

    /** @return where it ends */
    fun tag(text: String, x: Float, y: Float, color: Int = Color.TEXT_2, back: Int = Color.SURFACE_2): Float {
        val width = tagWidth(text)
        painter.panel(x, y, width, tagHeight, m.px(1.6f).toInt(), back)
        text(text, x + m.px(2.5f), y + middle(tagHeight, m.meta.line), m.meta, color, isStrong = true)
        return x + width
    }

    fun keyWidth(name: String) = round(painter.width(name, m.meta, isStrong = true)) + 2 * m.px(2.2f) + 2 * m.line

    /** A key of the keyboard. */
    fun key(name: String, x: Float, y: Float): Float {
        val width = keyWidth(name)
        painter.panel(x, y, width, keyHeight, m.px(1.5f).toInt(), Color.DEEP)
        painter.border(x, y, width, keyHeight, m.px(1.5f).toInt(), m.line, Color.LINE)
        text(name, x + m.px(2.2f) + m.line, y + middle(keyHeight, m.meta.line), m.meta, Color.CREAM, isStrong = true)
        return x + width
    }

    val keyHeight: Float get() = round(m.meta.size * 1.1f) + 2 * m.px(0.6f) + 2 * m.line

    /** A picture of something, and two letters of its [name] while there is none. */
    fun badge(name: String, of: Any, x: Float, y: Float, size: Float, radius: Float, line: Int, file: () -> ByteArray?) {
        painter.panel(x, y, size, size, m.px(radius).toInt(), Color.DEEP)
        painter.border(x, y, size, size, m.px(radius).toInt(), m.line, line)
        val picture = pictures.get(of, (size - 2 * m.line).toInt(), m.px(radius).toInt() - m.line.toInt(), file)
        if (picture != null) return painter.picture(picture, x + m.line, y + m.line)
        val letters = initials(name)
        val wide = painter.width(letters, m.meta, isStrong = true)
        text(letters, x + middle(size, wide), y + middle(size, m.meta.line), m.meta, Color.CREAM, isStrong = true)
    }

    /** The background of a row: with the mouse over it, or with a stripe before it. */
    fun row(x: Float, y: Float, width: Float, height: Float, isOver: Boolean, back: Int = 0, stripe: Int = 0) {
        if (stripe != 0) {
            painter.fill(x, y, width, height, back)
            painter.fill(x, y, m.px(1.5f), height, stripe)
        } else if (isOver) {
            painter.fill(x, y, width, height, Color.SURFACE)
        }
    }

    /**
     * Rows of the same height, as many as there is room for, and a bar beside them when there are more.
     *
     * @param each paints one, at its number and its upper edge
     */
    inline fun list(x: Float, y: Float, width: Float, height: Float, scroll: Scroll, count: Int, row: Float, each: (Int, Float) -> Unit) {
        val hidden = max(0f, count * row - height)
        if (isOver(x, y, width, height)) scroll.at -= wheel() * row * ROWS_AT_ONCE
        scroll.at = round(scroll.at.coerceIn(0f, hidden))
        painter.within(x, y, width, height) {
            val first = (scroll.at / row).toInt()
            for (i in first until min(count, first + (height / row).toInt() + 2)) each(i, y + i * row - scroll.at)
        }
        if (hidden > 0) bar(x + width, y, height, scroll, hidden)
    }

    fun wheel() = mouse.takeLines()

    fun bar(right: Float, y: Float, height: Float, scroll: Scroll, hidden: Float) {
        val thick = m.px(1.5f)
        val left = right - thick - m.px(0.5f)
        val size = max(m.px(10), round(height * height / (height + hidden)))
        val way = height - size
        val top = y + round(way * scroll.at / hidden)
        val reach = m.px(5)
        if (scroll.grip < 0 && !areFrozen && mouse.hasTaken(right - reach, top, reach, size) && isOver(right - reach, top, reach, size)) {
            scroll.grip = mouse.y - top
        }
        if (!mouse.isDown) scroll.grip = -1f
        if (scroll.grip >= 0) scroll.at = ((mouse.y - scroll.grip - y) / way * hidden).coerceIn(0f, hidden)
        val isLit = scroll.grip >= 0 || isOver(right - reach, top, reach, size)
        painter.panel(left, top, thick, size, (thick / 2).toInt(), if (isLit) Color.MUTED else Color.LINE_STRONG)
    }

    /** A field to look for something with. It has the keyboard as long as it is there. */
    fun search(text: String, hint: String, x: Float, y: Float, width: Float, isFocused: Boolean = true): String {
        val height = m.smallButton
        val edited = if (isFocused) keys.edit(text) else text
        val composition = if (isFocused) keys.composing else ""
        val seen = edited + composition
        painter.panel(x, y, width, height, m.roundInside, Color.DEEP)
        painter.border(x, y, width, height, m.roundInside, m.line, if (seen.isEmpty()) Color.LINE else Color.CREAM)
        val size = iconSize(m.meta)
        painter.icon(Icon.SEARCH, x + m.px(3.5f), y + middle(height, size), size, Color.SUBTLE)
        val left = x + m.px(10)
        val top = y + middle(height, m.meta.line)
        painter.within(left, y, width - m.px(12), height) {
            if (seen.isEmpty()) {
                text(hint, left, top, m.meta, Color.SUBTLE)
            } else {
                // The end is where something is typed, so that is what is seen of a long one.
                val over = max(0f, painter.width(seen, m.meta) + m.px(1) - (width - m.px(12)))
                val end = text(seen, left - over, top, m.meta, Color.TEXT)
                if (composition.isNotEmpty()) {
                    val from = end - painter.width(composition, m.meta)
                    painter.fill(round(from), y + height - m.px(3), round(end) - round(from), m.line, Color.CREAM)
                    painter.canvas.writing(from, y, end, y + height)
                }
                if (isFocused && System.nanoTime() / BLINK % 2 == 0L) painter.fill(round(end) + m.line, y + m.px(3), m.line, height - m.px(6), Color.CREAM)
            }
        }
        return edited
    }

    /** Along the whole width, going from one color to another that is so near that a step for each is smooth. */
    fun shade(x: Float, y: Float, width: Float, height: Float, radius: Int, from: Int, to: Int) {
        val steps = 9
        painter.panel(x, y, width, height, radius, from, Square.BELOW)
        for (i in 1 until steps) {
            val top = round(height * i / steps)
            if (top < radius) continue
            painter.fill(x, y + top, width, round(height * (i + 1) / steps) - top, mix(from, to, i / (steps - 1f)))
        }
    }

    /** @param on from 0 to 1, how far it has gone */
    fun toggle(x: Float, y: Float, on: Float) {
        val width = m.px(18)
        val height = m.px(10)
        val round = (height / 2).toInt()
        painter.panel(x, y, width, height, round, mix(Color.SURFACE_3, Color.SAGE, on))
        painter.border(x, y, width, height, round, m.line, mix(Color.LINE, Color.SAGE, on))
        val knob = height - 2 * round(m.px(1.8f))
        val edge = (height - knob) / 2
        painter.panel(round(x + edge + (width - 2 * edge - knob) * on), y + edge, knob, knob, (knob / 2).toInt(), mix(Color.TEXT_2, Color.ON_SAGE, on))
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        fun part(shift: Int): Int {
            val from = a ushr shift and 0xFF
            return round(from + ((b ushr shift and 0xFF) - from) * t).toInt() shl shift
        }
        return part(24) or part(16) or part(8) or part(0)
    }

    companion object {
        const val ROWS_AT_ONCE = 2
        private const val BLINK = 530_000_000L

        /** `Craft to Exile 2` is `CT`, `봇매니아` is `봇매`. */
        fun initials(name: String): String {
            val words = name.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
            return if (words.size > 1) "${words[0].first()}${words[1].first()}".uppercase() else name.take(2).uppercase()
        }
    }
}
