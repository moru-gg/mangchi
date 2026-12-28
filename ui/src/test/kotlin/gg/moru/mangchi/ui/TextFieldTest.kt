package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Pieces
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TextFieldTest {
    @Test
    fun `the Enter after our input method commits a syllable is taken exactly once`() {
        val keys = Keyboard()
        keys.composing = "기"
        keys.composing = ""
        keys.type('기'.code)
        keys.press(Key.ENTER)
        assertEquals("기", keys.text())
        assertTrue(keys.take(Key.ENTER))
        assertFalse(keys.take(Key.ENTER))
    }

    @Test
    fun `Shift and Control Enter remain available after the syllable is committed`() {
        for (control in listOf(false, true)) {
            val keys = Keyboard()
            keys.composing = "한"
            keys.composing = ""
            keys.type('한'.code)
            keys.press(Key.ENTER, control = control, shift = !control)
            assertEquals("한", keys.text())
            assertTrue(keys.take(Key.ENTER, control = control, shift = !control))
            assertFalse(keys.take(Key.ENTER, control = control, shift = !control))
        }
    }

    @Test
    fun `selection can replace words but never their tokens`() {
        val field = FieldText("Take %1\$s and %2\$d §aapples§r")
        field.selectAll()
        field.delete(false)
        assertNull(Pieces.unlike("Take %1\$s and %2\$d §aapples§r", field.text()))
        assertFalse(field.text().contains("Take"))
        field.selectAll()
        field.insert("받아요 ")
        assertNull(Pieces.unlike("Take %1\$s and %2\$d §aapples§r", field.text()))
        assertTrue(field.text().startsWith("받아요 "))
    }

    @Test
    fun `backspace and delete stop at a token and a token can move as a whole`() {
        val field = FieldText("a%1\$sb%2\$s")
        field.select(2)
        field.delete(true)
        assertEquals("a%1\$sb%2\$s", field.text())
        field.select(1)
        field.delete(false)
        assertEquals("a%1\$sb%2\$s", field.text())
        field.moveToken(1, 4)
        assertNull(Pieces.unlike("a%1\$sb%2\$s", field.text()))
        assertTrue(field.text().indexOf("%2\$s") < field.text().indexOf("%1\$s"))
        field.undo()
        assertEquals("a%1\$sb%2\$s", field.text())
    }

    @Test
    fun `caret selection and backspace keep surrogate pairs whole`() {
        val field = FieldText("가🛠나")
        field.select(2)
        field.move(-1, true)
        assertEquals("🛠", field.selected())
        field.insert("🌱")
        assertEquals("가🌱나", field.text())
        field.delete(true)
        assertEquals("가나", field.text())
        field.undo()
        assertEquals("가🌱나", field.text())
    }

    @Test
    fun `older games can deliver a surrogate pair in two frames`() {
        val keys = Keyboard()
        val pair = Character.toChars(0x1F331)
        keys.type(pair[0].code)
        assertEquals("", keys.text())
        keys.next()
        keys.type(pair[1].code)
        val field = FieldText(keys.text())
        assertEquals(1, field.caret)
        field.delete(true)
        assertEquals("", field.text())
    }

    @Test
    fun `new lines and pasted CRLF stay editable without changing values`() {
        val field = FieldText("%s")
        field.insert("\r\n두 줄\n")
        assertEquals("%s\n두 줄\n", field.text())
        field.delete(true)
        assertEquals("%s\n두 줄", field.text())
        assertNull(Pieces.unlike("%s", field.text()))
    }
}
