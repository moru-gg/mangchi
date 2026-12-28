package gg.moru.mangchi.core

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.io.TempDir

/** All that a game says, whose it is and what it is there for. */
class AllTextsTest {
    @TempDir
    lateinit var folder: Path

    /** @param files what the mods have in English, by their names */
    private fun rows(
        english: Map<String, String>, shown: Map<String, String>, files: Map<String, String> = emptyMap(), edits: List<Edit> = emptyList(),
        code: Map<String, String> = emptyMap(), seen: Set<String> = emptySet(),
    ): TextRows {
        val packs = object : Packs {
            override val names get() = files.keys
            override fun files(name: String, path: String) = listOfNotNull(files[name].takeIf { path == "lang/en_us.json" }?.byteInputStream())
        }
        return AllTexts(Game(Loader.FORGE, "1.20.1", folder, Said()), "ko_kr").rows(english, packs, english + shown, edits, mapOf("create" to code)) { seen }
    }

    private fun hashed(text: String, before: String = "moru.shown.") = before + SourceHash.hex(text)

    @Test
    fun `a text has the mod whose file it is in, and its key says what it is`() {
        val code = hashed("Only %d", "moru.create.")
        val rows = rows(
            mapOf(
                "item.create.wrench" to "Wrench", "item.create.wrench.tooltip" to "Turns things", "block.create.item.shaft" to "Shaft",
                "create.gui.speed" to "Speed: %s", "forge.mods" to "Mods", code to "Only %s", "key.mangchi.open" to "Open", "create.nothing" to " ",
                "create.arrow" to "→", "create.id" to "Jade",
            ),
            mapOf("item.create.wrench" to "렌치", code to "%s개만", "create.gui.speed" to "Speed: %s"),
            mapOf("addon" to """{"item.create.wrench": "Wrench"}""", "create" to """{"create.gui.speed": "Speed: %s", "create.arrow": "→"}""", "broken" to "{"),
            code = mapOf(code to "Only %d"),
        )
        assertEquals("addon" to TextKind.ITEM, rows["item.create.wrench"]!!.run { mod to kind }, "another mod may name a thing of this one")
        assertEquals("create" to TextKind.CODE, rows[code]!!.run { mod to kind })
        assertEquals("Only %d" to "%s개만", rows[code]!!.run { source to shown }, "its key has the hash of what is in the code, and not of what the game has read")
        assertEquals("forge", rows["forge.mods"]!!.mod, "it is in no file of a mod")
        assertEquals(
            listOf(TextKind.TOOLTIP, TextKind.BLOCK, TextKind.SCREEN),
            listOf("item.create.wrench.tooltip", "block.create.item.shaft", "create.gui.speed").map { rows[it]!!.kind },
        )
        assertEquals(setOf("item.create.wrench", code, "create.arrow"), rows.all.filter { it.isTranslated }.mapTo(HashSet()) { it.key })
        assertNull(rows["key.mangchi.open"], "ours is in every language")
        assertNull(rows["create.nothing"])
    }

    @Test
    fun `a key tells by its steps what it is for, and not by a word that is in one`() {
        val kinds = mapOf(
            "item.mekanism.configurator" to TextKind.ITEM, "item.botania.lexicon" to TextKind.ITEM, "item.some.guide_book" to TextKind.ITEM,
            "block.some.quest" to TextKind.BLOCK, "entity.some.page" to TextKind.OTHER, "item.some.sword.tooltip" to TextKind.TOOLTIP,
            "item.some.sword.desc" to TextKind.TOOLTIP, "item.some.sword.lore_2" to TextKind.TOOLTIP, "tooltip.some.shift" to TextKind.TOOLTIP,
            "botania.page.dandelion0" to TextKind.BOOK, "some.entry.first.title" to TextKind.BOOK, "some.descender.up" to TextKind.OTHER,
            "gui.some.done" to TextKind.SCREEN, "some.config.range" to TextKind.SCREEN, "item.theoneprobe.probe.name" to TextKind.ITEM,
        )
        val rows = rows(kinds.mapValues { "Text" }, emptyMap())
        assertEquals(kinds, rows.all.associate { it.key to it.kind })
    }

    @Test
    fun `what the modpack says itself is known by its files, by what was changed and by what was drawn`() {
        folder.put("config/ftbquests/quests/chapters/first.snbt", """{ id: "0A" title: "Welcome aboard" }""")
        val edit = Edit(hashed("An old tale"), "", "An old tale", "옛이야기", "오래된 이야기", 1)
        val script = "&6Made by hand"
        val rows = rows(
            emptyMap(), mapOf(hashed("Welcome aboard") to "어서 와요", edit.key to "옛이야기", hashed(script) to "&6손으로 만들었어요", hashed("Never seen") to "본 적 없는 글"),
            edits = listOf(edit), seen = setOf("  §6Made by hand", "§6Made by hand", "Somebody else's"),
        )
        assertEquals("어서 와요" to TextKind.QUEST, rows["moru.shown.${SourceHash.hex("Welcome aboard")}"]!!.run { shown to kind })
        assertEquals("An old tale", rows[edit.key]!!.source)
        assertEquals(listOf("Welcome aboard", "An old tale"), rows.all.map { it.source })

        assertEquals(emptyList(), rows.find("본 적 없는 글", emptyList()))
        val found = rows.find("손으로 만들었어요", emptyList()).single()
        assertEquals(hashed(script) to script, found.key to found.source)
        assertEquals(3, rows.all.size)
        rows.show(mapOf(found.key to "&6직접 만들었어요", edit.key to "오래된 이야기"))
        assertEquals(listOf("어서 와요", "오래된 이야기", "&6직접 만들었어요"), rows.all.map { it.shown })
        assertEquals("&6손으로 만들었어요", rows[found.key]!!.translation)
        assertEquals(found.key, rows.find("직접 만들었어요", emptyList()).single().key)
        rows.show(emptyMap())
        assertEquals("&6손으로 만들었어요", rows[found.key]!!.shown)
    }
}
