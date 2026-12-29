package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Overview
import gg.moru.mangchi.core.Part
import gg.moru.mangchi.core.Switch
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import org.junit.jupiter.api.io.TempDir
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MoruSwitchTest {
    @TempDir
    lateinit var folder: Path

    private class Screen(val page: Page, across: Int = 1280, down: Int = 720, scale: Int = 3) : java.io.Closeable {
        val paper = Paper(across, down, scale.toFloat())
        val mouse = Mouse()
        val c = Controls(Painter(gameFaces()), mouse, Keyboard()).apply { m = Measures(across, down, scale) }

        fun draw() {
            paper.clear()
            c.painter.begin(paper)
            page.content(c, 0f, 0f, page.width(c.m), page.height(c.m))
            c.painter.end()
            mouse.next()
            val last = c.last
            c.last = null
            last?.invoke()
        }

        fun click(text: String) {
            val at = paper.writing.first { it.text == text }
            mouse.press(at.x + 2f, at.y + 2f)
            mouse.release()
            draw()
        }

        override fun close() {
            page.closed()
            c.pictures.close()
        }
    }

    @Test
    fun `dependent choices rest without moving or losing their values`() {
        for (language in listOf("ko_kr", "en_us")) TranslatorFixture(folder.resolve(language)).use { fixture ->
            val supply = fixture.supply
            supply.turn(Switch.MORU, true)
            val words = Words.of(language)
            val dependent = listOf(Switch.CODE, Switch.QUESTS, Switch.PICTURES, Switch.GUIDE_PICTURES, Switch.MENU_PICTURES, Switch.LOGOS)
            dependent.forEach { supply.turn(it, true) }
            val page = Preferences(supply, words, null, KeyChoice(TypingKey(supply, words)), null, {}, {}, {}, {}, capable = false)
            val scroll = get<Scroll>(page, "at")
            scroll.at = 6f
            Screen(page).use { screen ->
                screen.draw()
                val labels = dependent.take(3).map(words::switch)
                val before = screen.paper.writing.filter { it.text in labels }.associateBy { it.text }
                val position = scroll.at
                screen.click(words.switch(Switch.MORU))
                assertFalse(supply.isOn(Switch.MORU))
                screen.draw()
                assertEquals(position, scroll.at)
                for (label in labels) {
                    val original = before.getValue(label)
                    val resting = screen.paper.writing.first { it.text == label }
                    assertEquals(original.x to original.y, resting.x to resting.y)
                    assertTrue(resting.color ushr 24 < original.color ushr 24)
                    screen.click(label)
                }
                for (switch in dependent.drop(3)) screen.click(words.switch(switch))
                assertTrue(dependent.all(supply::isOn))
                val updating = supply.isOn(Switch.UPDATES)
                screen.click(words.switch(Switch.UPDATES))
                assertEquals(!updating, supply.isOn(Switch.UPDATES))
                screen.click(words.switch(Switch.MORU))
                assertTrue(supply.isOn(Switch.MORU))
                screen.click(words.switch(Switch.CODE))
                assertFalse(supply.isOn(Switch.CODE))
                assertEquals(position, scroll.at)
            }
        }
    }

    @Test
    fun `home has no active translation counts while off and enables without resizing`() {
        TranslatorFixture(folder).use { fixture ->
            val words = Words.of("ko_kr")
            fixture.supply.turn(Switch.MORU, true)
            val shown = moruShown(fixture, words)
            var reports = 0
            val page = Home(shown, {}, { reports++ }, {})
            Screen(page).use { screen ->
                screen.draw()
                assertTrue(words.ofAll in screen.paper.texts)
                val height = page.height(screen.c.m)
                fixture.supply.turn(Switch.MORU, false)
                screen.draw()
                assertEquals(height, page.height(screen.c.m))
                assertTrue(words.moruOff in screen.paper.texts)
                assertTrue(words.modsOnly in screen.paper.texts)
                assertFalse(words.ofAll in screen.paper.texts)
                screen.click(words.works)
                screen.click(words.fails)
                assertEquals(0, reports)
                screen.click(words.enableMoru)
                assertTrue(fixture.supply.isOn(Switch.MORU))
                screen.draw()
                assertEquals(height, page.height(screen.c.m))
                assertTrue(words.ofAll in screen.paper.texts)
                assertFalse(words.moruOff in screen.paper.texts)
            }
        }
    }

    @Test
    fun `an editor with a pending read shows off instead of an endless wait`() {
        TranslatorFixture(folder).use { fixture ->
            val words = Words.of("en_us")
            fixture.supply.turn(Switch.MORU, true)
            fixture.result = CompletableFuture()
            val page = TextList(fixture.supply, fixture.translator, words, { true }, {}, {}, {})
            Screen(page).use { screen ->
                screen.draw()
                assertTrue(words.loading in screen.paper.texts)
                fixture.supply.turn(Switch.MORU, false)
                screen.draw()
                assertTrue(words.moruOff in screen.paper.texts)
                assertFalse(words.loading in screen.paper.texts)
                screen.click(words.enableMoru)
                screen.draw()
                assertTrue(fixture.supply.isOn(Switch.MORU))
                assertTrue(words.loading in screen.paper.texts)
            }
        }
    }

    @Test
    fun `the first world notice says off instead of a percentage and asks for no review`() {
        TranslatorFixture(folder).use { fixture ->
            val words = Words.of("ko_kr")
            fixture.supply.turn(Switch.MORU, false)
            val shown = moruShown(fixture, words)
            val paper = Paper(1280, 720, 3f).apply { where = Canvas.Place.WORLD }
            val notice = ThereNotice(gameFaces(), shown, "F6")
            NoticePanel::class.java.getDeclaredField("time").apply { isAccessible = true }.setFloat(notice, 250f)
            NoticePanel::class.java.getDeclaredField("there").apply { isAccessible = true }.setFloat(notice, 1f)
            notice.frame(paper, -1f, -1f)
            assertTrue(words.moruOff in paper.texts)
            assertFalse(paper.texts.any { it.contains('%') })
            assertTrue("F6" in paper.texts)
            var seen = false
            val review = GoodNotice(gameFaces(), shown, {}, {}).apply { whenSeen = { seen = true } }
            paper.clear()
            paper.where = Canvas.Place.PAUSE
            review.frame(paper, -1f, -1f)
            assertTrue(review.isOver)
            assertTrue(paper.texts.isEmpty())
            notice.closed()
            review.closed()
            assertFalse(seen)
        }
    }
}

internal fun moruShown(fixture: TranslatorFixture, words: Words): Shown {
    val part = Part::class.java.constructors.single()
    val parts = listOf(
        part.newInstance("workshop", 3200, 2400, 500, fixture.credit) as Part,
        part.newInstance("forest", 1800, 1200, 300, fixture.credit) as Part,
    )
    val overview = Overview::class.java.constructors.first { it.parameterCount == 6 }
        .newInstance(fixture.credit, emptyList<Any>(), parts, emptySet<String>(), true, emptySet<Any>()) as Overview
    return Shown(fixture.supply, fixture.folder, null, words).apply {
        put(this, "last", overview)
        put(this, "modpack", Thing(null, fixture.credit.name, parts, true) { null })
    }
}
