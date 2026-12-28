package gg.moru.mangchi.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TwoNamesTest {
    @Test
    fun `a name has the English one behind it`() {
        assertEquals("다이아몬드 (Diamond)", TwoNames.of("Diamond", "다이아몬드"))
        assertEquals("축 (Shaft)", TwoNames.of(" Shaft\n", "축 "))
        for (key in listOf("block.create.shaft", "entity.minecraft.pig", "effect.minecraft.speed", "enchantment.minecraft.mending", "biome.minecraft.plains",
            "fluid_type.create.honey", "tile.stone.name", "item.botania:lexicon.name", "item.book.name", "item.x.guide.name", "effect.moveSpeed",
            "item.minecraft.potion.effect.swiftness", "Item.x.orb")) {
            assertTrue(TwoNames.isName(key), key)
        }
    }

    @Test
    fun `what is no name stays as it is`() {
        for (key in listOf("item.x.slot_description", "item.x.guide.page2", "item.x.lore[1]", "subtitles.entity.cow.milk", "item.x.tooltip_3", "block.x.desc",
            "item.x.lore.name", "item.x.guide.page.name", "item.name",
            "attribute.name.generic.luck", "itemGroup.create.base", "container.chest", "itemx.y", "item.unbreakable", "item", ".item", "")) {
            assertFalse(TwoNames.isName(key), key)
        }
        assertNull(TwoNames.of("Gives you wings.", "날개를 줘요"))
        assertNull(TwoNames.of("Red, green and blue", "빨강과 초록과 파랑"))
        assertNull(TwoNames.of("Applies to:", "적용 대상:"))
        assertNull(TwoNames.of("A name that has a few more words", "말이 많은 이름"))
    }

    @Test
    fun `nor does one that gains nothing or has no room for it`() {
        for ((english, said) in listOf(
            "Stone" to "Stone", "stone" to "STONE ", "TNT" to "tnt", "§aOrb" to "구슬", "Orb of %s" to "%s의 구슬", "Orb (Red)" to "구슬", "Orb" to "구슬 (빨강)", "{0}" to "것",
            "Ox" to "소", "" to "것", "Orb" to " ", "Something with a name far too long" to "것", "Thirty letters and two are here." to "것",
        )) assertNull(TwoNames.of(english, said), "$english, $said")
        assertNull(TwoNames.of("A long name of a thing", "것".repeat(40)))
    }
}
