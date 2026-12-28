package gg.moru.mangchi.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The moru app has the same file, and puts the mod only into packs for these games. */
class GamesTest {
    @Test
    fun `the app offers the mod for the games it runs in`() {
        assertEquals(About.GAMES.split(';').map { it.trim() }, File("../data/text/games.txt").readLines())
    }
}
