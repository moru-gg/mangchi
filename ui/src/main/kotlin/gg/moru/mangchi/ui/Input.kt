package gg.moru.mangchi.ui

/** What the mouse is doing, as of this frame. */
internal class Mouse {
    var x = 0f
    var y = 0f
    var isDown = false
        private set
    var began = false
        private set
    private var downX = 0f
    private var downY = 0f
    private var isReleased = false
    private var lines = 0f

    fun press(x: Float, y: Float) {
        isDown = true
        began = true
        this.x = x
        this.y = y
        downX = x
        downY = y
    }

    fun release() {
        isReleased = isDown
        isDown = false
    }

    fun turn(lines: Float) {
        this.lines += lines
    }

    /** How far the wheel was turned; whoever asks first has it. */
    fun takeLines(): Float = lines.also { lines = 0f }

    /** What has happened until now has been seen by everyone. */
    fun next() {
        began = false
        isReleased = false
        lines = 0f
    }

    fun isOver(x: Float, y: Float, width: Float, height: Float) = isIn(this.x, this.y, x, y, width, height)

    /** Something that was taken here is still held, wherever the mouse is by now. */
    fun hasTaken(x: Float, y: Float, width: Float, height: Float) = isDown && isIn(downX, downY, x, y, width, height)

    /** A click counts when it began and ended in the same place. */
    fun isHolding(x: Float, y: Float, width: Float, height: Float) =
        hasTaken(x, y, width, height) && isOver(x, y, width, height)

    fun isClicking(x: Float, y: Float, width: Float, height: Float) =
        isReleased && isOver(x, y, width, height) && isIn(downX, downY, x, y, width, height)

    private fun isIn(px: Float, py: Float, x: Float, y: Float, width: Float, height: Float) =
        px >= x && px < x + width && py >= y && py < y + height
}

/** The keys that do something here, by the numbers the game has for them. */
internal enum class Key(val code: Int) {
    ESCAPE(256), ENTER(257), TAB(258), BACKSPACE(259), DELETE(261), RIGHT(262), LEFT(263),
    DOWN(264), UP(265), PAGE_UP(266), PAGE_DOWN(267), HOME(268), END(269), ENTER_TOO(335),
    A(65), C(67), F(70), S(83), V(86), X(88), Z(90);

    companion object {
        fun of(code: Int): Key? = values().find { it.code == code }?.let { if (it == ENTER_TOO) ENTER else it }
    }
}

/** What the keyboard has done since the last frame. */
internal class Keyboard {
    private class Stroke(val key: Key, val control: Boolean, val shift: Boolean, val alt: Boolean)
    private val pressed = ArrayList<Stroke>()
    private val typed = StringBuilder()
    private var highSurrogate = '\u0000'

    /** What is not typed yet, but on its way. */
    var composing = ""

    var shift = false
        private set

    /** Backspace first takes back what was typed since the last frame, as each part of a Korean syllable is. */
    fun press(key: Key, control: Boolean = false, shift: Boolean = false, alt: Boolean = false) {
        this.shift = shift
        if (key == Key.BACKSPACE && typed.isNotEmpty() && !control && !alt) {
            typed.setLength(typed.offsetByCodePoints(typed.length, -1))
        } else pressed += Stroke(key, control, shift, alt)
    }

    fun type(codePoint: Int) {
        if (codePoint in 0xD800..0xDBFF) {
            highSurrogate = codePoint.toChar()
            return
        }
        if (codePoint in 0xDC00..0xDFFF) {
            if (highSurrogate != '\u0000') typed.appendCodePoint(Character.toCodePoint(highSurrogate, codePoint.toChar()))
        } else if (Character.isValidCodePoint(codePoint) && !Character.isISOControl(codePoint)) typed.appendCodePoint(codePoint)
        highSurrogate = '\u0000'
    }

    /** Whether it was pressed; whoever asks first has it. */
    fun take(key: Key, control: Boolean = false, shift: Boolean = false, alt: Boolean = false): Boolean {
        val at = pressed.indexOfFirst { it.key == key && it.control == control && it.shift == shift && it.alt == alt }
        if (at < 0) return false
        pressed.removeAt(at)
        return true
    }

    fun text(): String = typed.toString().also { typed.setLength(0) }

    /** @return the text as it is after what was typed */
    fun edit(text: String): String {
        var edited = text
        while (take(Key.BACKSPACE)) if (edited.isNotEmpty()) edited = edited.substring(0, edited.offsetByCodePoints(edited.length, -1))
        return edited + text()
    }

    fun next() {
        pressed.clear()
        typed.setLength(0)
    }
}
