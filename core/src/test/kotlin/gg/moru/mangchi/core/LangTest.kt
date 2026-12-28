package gg.moru.mangchi.core

import kotlin.test.Test
import kotlin.test.assertEquals

class LangTest {
    @Test
    fun `each line is a key and its text`() {
        val blanks = HashMap<String, Lang.Blanks>()
        val lines = Lang.read("\uFEFF#a comment\r\n one = First \rtwo=a=b\nnothing\nempty=\nsame=old\nsame=C:\\new", blanks)
        assertEquals(mapOf("one" to "First", "two" to "a=b", "empty" to "", "same" to "C:\\new"), lines)
        assertEquals(mapOf("one" to " 하나 "), blanks.mapValues { it.value.around("하나") })
    }

    @Test
    fun `escapes only where the file says so`() {
        assertEquals(mapOf("a" to "x\\ny"), Lang.read("a=x\\ny"))
        assertEquals(mapOf("a" to "x\ny", "b" to "\\q", "c" to "\"it\""), Lang.read("a=x\\ny\nb=\\q\nc=\"it\"\n# Parse_Escapes\n#parse_escapes"))
    }
}
