package gg.moru.mangchi.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The app asks the same of a text before it says that the mod will find it. */
class PhraseTest {
    @Test
    fun `the mod and the app agree on what is more than a word`() {
        val phrases = Regex("\"([^\"\\\\]*)\": (true|false)").findAll(File("../data/text/found.json").readText()).toList()
        for (phrase in phrases) assertEquals(phrase.groupValues[2].toBoolean(), Phrase.isOne(phrase.groupValues[1]), phrase.groupValues[1])
        assertTrue(phrases.size > 10)
    }
}
