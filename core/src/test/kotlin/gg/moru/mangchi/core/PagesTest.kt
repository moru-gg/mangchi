package gg.moru.mangchi.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** Where a page may stand, and which one it is a translation of. The app and moru.gg have the same file. */
class PagesTest {
    private val known = Json.read(File("../data/text/pages.json").readText()) as Map<*, *>
    private val language = known["language"] as String

    @Test
    fun `a page stands where its mod has one in English for it`() {
        for ((path, english) in known["pages"] as Map<*, *>) {
            assertEquals(english, Pages.original(path as String, language), path)
        }
    }

    @Test
    fun `whatever has an original may be a page`() {
        for ((path, english) in known["pages"] as Map<*, *>) {
            val folder = (path as String).split('/')[1]
            fun mayBe(page: String) = Pages.mayBe(folder, page, language)
            if (english != null) assertEquals(true, mayBe(path) && mayBe(english as String), path)
        }
        assertEquals(false, Pages.mayBe("credits", "gears/credits/thanks.txt", language))
        assertEquals(false, Pages.mayBe("models", "gears/models/item/oak_log.json", language))
    }
}
