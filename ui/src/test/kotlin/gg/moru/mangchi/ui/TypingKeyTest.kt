package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Game
import gg.moru.mangchi.core.Loader
import gg.moru.mangchi.core.Log
import gg.moru.mangchi.core.Supply
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class TypingKeyTest {
    @TempDir
    lateinit var folder: Path

    private object Quiet : Log {
        override fun info(message: String) = Unit
        override fun warn(message: String, cause: Throwable) = Unit
    }

    @Test
    fun `it is one that writes nothing, and one of the usual two takes it away again`() {
        val supply = Supply(Game(Loader.FABRIC, "1.20.1", folder, Quiet))
        val key = KeyChoice(TypingKey(supply, Words.of("ko_kr")))
        assertEquals("한/영", key.name)

        key.isWaiting = true
        key.take('R'.code, false)
        // Shift goes down before the space bar does.
        key.take(340, true)
        assertTrue(key.isWaiting)
        key.take(32, true)
        assertFalse(key.isWaiting)
        assertEquals("Shift + Space", key.name)

        key.isWaiting = true
        key.take(Key.ESCAPE.code, false)
        assertFalse(key.isWaiting)
        assertEquals(Hotkey.SHIFT_SPACE, supply.typingKey)

        key.isWaiting = true
        key.take(346, false)
        assertEquals("한/영" to 0, key.name to supply.typingKey)
    }
}
