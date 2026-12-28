package gg.moru.mangchi.core

import kotlin.test.Test
import kotlin.test.assertEquals

class PageTextsTest {
    @Test
    fun `what a page says is found in the English one`() {
        val ours = """{"name": "포탈 만들기", "icon": "minecraft:pumpkin", "pages": [{"type": "text", "text": "웅덩이를 파요."}, "늪"]}"""
        val english = """{"name": "Making a Portal", "icon": "minecraft:pumpkin", "pages": [{"type": "text", "text": "Dig a pool."}, "Swamp", "More"]}"""
        assertEquals(
            mapOf("포탈 만들기" to "Making a Portal", "웅덩이를 파요." to "Dig a pool.", "늪" to "Swamp"),
            PageTexts.english(ours.byteInputStream(), english.byteInputStream()),
        )
    }
}
