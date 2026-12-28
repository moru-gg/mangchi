package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Supply

/** One more key between Korean and English, for keyboards that have none. The two that others have always do it. */
internal class TypingKey(private val supply: Supply, private val words: Words) : Hotkey {
    override fun name(): String = called(supply.typingKey) ?: USUAL

    override fun other(): String? = null

    override fun change(key: Int) {
        supply.typingKey = key
    }

    /** Only one that nobody needs while he writes. Whoever presses one of the usual two wants no other. */
    override fun take(key: Int, isShifted: Boolean): Boolean {
        val pressed = if (key == SPACE && isShifted) Hotkey.SHIFT_SPACE else key
        if (pressed == RIGHT_ALT || pressed < 0) change(0) else if (called(pressed) != null) change(pressed) else return false
        return true
    }

    private fun called(key: Int) = when (key) {
        RIGHT_CONTROL -> words.rightControl
        CAPS_LOCK -> "Caps Lock"
        INSERT -> "Insert"
        SCROLL_LOCK -> "Scroll Lock"
        PAUSE -> "Pause"
        Hotkey.SHIFT_SPACE -> "Shift + Space"
        else -> null
    }

    private companion object {
        const val USUAL = "한/영"
        const val SPACE = 32
        const val INSERT = 260
        const val CAPS_LOCK = 280
        const val SCROLL_LOCK = 281
        const val PAUSE = 284
        const val RIGHT_CONTROL = 345
        const val RIGHT_ALT = 346
    }
}
