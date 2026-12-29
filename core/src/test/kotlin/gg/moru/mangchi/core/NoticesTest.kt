package gg.moru.mangchi.core

import gg.moru.mangchi.core.Notices.Notice
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.io.TempDir

class NoticesTest {
    @TempDir
    lateinit var folder: Path

    private var now = 0L
    private var isOn = true
    private var isShown = true
    private var overview = overview("a", ours = 10)

    private fun overview(modpack: String, ours: Int, isWhole: Boolean = true) =
        Overview(Credit(modpack, "Craft to Exile 2", null, "model"), emptyList(), listOf(Part("create", 10, ours, 0, null)), emptySet(), isWhole)

    private fun start() = Notices(State(Folder(folder, Said())), { now }, { isOn }, { isShown }) { overview }.apply { begin() }

    private fun play() {
        now += 21 * 60 * 1_000_000_000L
    }

    @Test
    fun `a player hears once that there are translations, and is asked once, days later, whether they are good`() {
        val first = start()
        assertEquals(Notice.THERE, first.due())
        first.end(Notice.THERE)
        repeat(20) { play() }
        assertNull(first.due(), "the first evening, however long it is")

        start()
        val third = start()
        assertNull(third.due(), "the game has only just begun")
        play()
        assertEquals(Notice.GOOD, third.due())
        third.askLater()
        assertNull(third.due())

        repeat(2) { start() }
        val sixth = start()
        play()
        assertEquals(Notice.GOOD, sixth.due())
        sixth.end(Notice.GOOD)
        repeat(5) { start() }
        val last = start()
        play()
        assertNull(last.due())

        overview = overview("b", ours = 10)
        repeat(2) { start() }
        val other = start()
        play()
        assertEquals(Notice.GOOD, other.due(), "another translation is another question")
    }

    @Test
    fun `who has nothing from us, or wants to hear nothing, hears nothing`() {
        overview = overview("a", ours = 0)
        assertNull(start().due())
        overview = overview("a", ours = 10, isWhole = false)
        assertNull(start().due(), "nobody knows yet how much there is")
        overview = overview("a", ours = 10)
        isOn = false
        val quiet = start()
        assertNull(quiet.due())
        isOn = true
        assertEquals(Notice.THERE, quiet.due())
    }

    @Test
    fun `who has turned them off hears that they are there, and is asked only about what he has seen`() {
        isShown = false
        val first = start()
        assertEquals(Notice.THERE, first.due())
        first.end(Notice.THERE)
        repeat(3) { start() }
        val without = start()
        play()
        assertNull(without.due())
        isShown = true
        without.turnedOn()
        play()
        assertNull(without.due(), "none of those starts had any")

        repeat(2) { start() }
        val third = start()
        play()
        isShown = false
        assertNull(third.due())
        isShown = true
        third.turnedOn()
        assertNull(third.due(), "they are back only now")
        play()
        assertEquals(Notice.GOOD, third.due())
    }
}
