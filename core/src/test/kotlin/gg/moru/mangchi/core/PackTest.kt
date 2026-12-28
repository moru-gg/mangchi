package gg.moru.mangchi.core

import java.io.IOException
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PackTest {
    private fun pack() = Pack.Builder().run {
        add("assets/create/lang/ko_kr.json", mapOf("shaft" to "축"))
        add("assets/create/patchouli_books/guide/ko_kr/start.json", "시작".repeat(10_000))
        add("assets/createaddon/lang/ko_kr.json", "{}")
        add("empty.txt", "")
        build()
    }

    private fun Pack.text(path: String) = String(open(path).use { it.readBytes() }, Charsets.UTF_8)

    @Test
    fun `gives back what was put in, also from the disk`() {
        for (pack in listOf(pack(), Pack(pack().zip))) {
            assertEquals("{\"shaft\":\"축\"}", pack.text("assets/create/lang/ko_kr.json"))
            assertEquals("시작".repeat(10_000), pack.text("assets/create/patchouli_books/guide/ko_kr/start.json"))
            assertEquals("", pack.text("empty.txt"))
            assertTrue(pack.has("empty.txt"))
            assertFalse(pack.has("assets/create"))
            assertEquals(2, pack.under("assets/create/").size)
        }
    }

    @Test
    fun `is a ZIP like any other, and the same for the same texts`() {
        assertContentEquals(pack().zip, pack().zip)
        val names = ZipInputStream(pack().zip.inputStream()).use { zip -> generateSequence { zip.nextEntry?.name }.toList() }
        assertEquals(4, names.size)
    }

    @Test
    fun `holds more files than a modpack has mods`() {
        val pack = Pack.Builder().run {
            repeat(3_000) { add("assets/mod$it/lang/ko_kr.json", "$it") }
            build()
        }
        assertEquals("2999", pack.text("assets/mod2999/lang/ko_kr.json"))
    }

    @Test
    fun `more files than a ZIP can count do no harm`() {
        val pack = Pack.Builder().run {
            repeat(70_000) { add("assets/create/patchouli_books/$it.json", "") }
            build()
        }
        assertTrue(pack.has("assets/create/patchouli_books/0.json"))
        assertFalse(pack.has("assets/create/patchouli_books/69999.json"))
    }

    @Test
    fun `knows the texts in the mods' code again, also from the disk`() {
        val texts = mapOf(
            "create" to mapOf("moru.create.0" to "Speed: %s"), "steam_n_rails" to mapOf("moru.steam_n_rails.1" to "Two\nlines"),
            "InfernalMobs" to mapOf("moru.InfernalMobs.2" to "Rare"),
        )
        val pack = pack().withEnglish(texts)
        for (each in listOf(pack, Pack(pack.zip))) assertEquals(texts, each.english)
        assertTrue(pack.has("assets/infernalmobs/lang/en_us.json"))
        assertEquals("{\"shaft\":\"축\"}", pack.text("assets/create/lang/ko_kr.json"))
        assertEquals(emptyMap(), pack().english)
    }

    @Test
    fun `half a file is no pack`() {
        val zip = pack().zip
        assertFailsWith<IOException> { Pack(zip.copyOf(zip.size / 2)) }
        assertFailsWith<IOException> { Pack(ByteArray(0)) }
    }
}
