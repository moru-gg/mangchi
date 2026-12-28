package gg.moru.mangchi.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class KeyboardTest {
    @Test
    fun `what is typed and taken back within one frame leaves the rest as it was`() {
        val keys = Keyboard()
        keys.type('ㅎ'.code)
        keys.press(Key.BACKSPACE)
        keys.type('하'.code)
        assertEquals("가하", keys.edit("가"))
        keys.press(Key.BACKSPACE)
        keys.type('나'.code)
        assertEquals("가나", keys.edit("가하"))
    }
}
