package gg.moru.mangchi.core

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.io.TempDir

class OptionsTest {
    @TempDir
    lateinit var game: Path

    @Test
    fun `reads the language as the game will`() {
        assertNull(Options.language(game))
        game.put("options.txt", "version:3465\r\nlang:en_us\r\nguiScale:3\r\nlang:ja_jp\r\n")
        assertEquals("ja_jp", Options.language(game))
        game.put("options.txt", "guiScale:3\nlastServer:lang:de_de\n")
        assertNull(Options.language(game))
        game.put("options.txt", ByteArray(100) { it.toByte() })
        assertNull(Options.language(game))
    }

    @Test
    fun `a modpack's defaults count until there is a file`() {
        game.put("config/defaultoptions/options.txt", "lang:de_de\n")
        assertEquals("de_de", Options.language(game))
        game.put("config/yosbr/options.txt", "lang:fr_fr\n")
        assertEquals("fr_fr", Options.language(game))
        game.put("options.txt", "lang:en_us\n")
        assertEquals("en_us", Options.language(game))
    }
}
