package gg.moru.mangchi.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class JsonTextTest {
    @Test
    fun `all in JSON but its texts stays`() {
        val line = "{\"text\":\"\",\"extra\":[{\"text\":\"Click\",\"underlined\":true,\"clickEvent\":{\"action\":\"change_page\",\"value\":\"Click\"}," +
            "\"hoverEvent\":{\"action\":\"show_text\",\"contents\":{\"text\":\"Click\"}}},\" \",{\"translate\":\"Click\",\"with\":[\"Click\"]}]}"
        assertEquals(
            line.replaceFirst("\"Click\"", "\"\\\"눌러요\\\"\""),
            JsonText.translated(line) { if (it == "Click") "\"눌러요\"" else it },
        )
        assertSame(line, JsonText.translated(line) { it })
    }

    @Test
    fun `what only looks like JSON is a text`() {
        for (line in listOf("[Optional]", "{image:a:b.png}", "[\"open", " {@pagebreak}", "Plain", "", "[".repeat(1_000))) {
            assertEquals("<$line>", JsonText.translated(line) { "<$it>" })
        }
    }
}
