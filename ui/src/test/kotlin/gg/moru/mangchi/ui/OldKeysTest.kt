package gg.moru.mangchi.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class OldKeysTest {
    @Test
    fun `a key is the same one with both numbers`() {
        assertEquals(mapOf(64 to 295, 1 to 256, 23 to 'I'.code, 82 to 320, 157 to 345), listOf(64, 1, 23, 82, 157).associateWith(OldKeys::toNew))
        val known = (1..255).filter { OldKeys.toNew(it) >= 0 }
        assertEquals(known, known.map { OldKeys.toOld(OldKeys.toNew(it)) })
    }

    @Test
    fun `one of a mouse or of another keyboard is none`() {
        for (key in listOf(0, -100, 112, 300)) assertEquals(-1, OldKeys.toNew(key))
        assertEquals(0, OldKeys.toOld(-1))
    }
}
