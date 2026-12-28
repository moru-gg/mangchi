package gg.moru.mangchi.ui

import gg.moru.mangchi.core.About
import gg.moru.mangchi.core.Checks
import gg.moru.mangchi.core.Credit
import gg.moru.mangchi.core.Fault
import gg.moru.mangchi.core.Game
import gg.moru.mangchi.core.Loader
import java.util.EnumSet
import kotlin.math.round

/** What somebody can say something about: a translation, and the mod or modpack a player sees it in. */
internal class Subject(val thing: Thing, val credit: Credit)

/** Tells the site that a translation works, or why it does not. What goes there is said in a sentence, and to the letter. */
internal class Say(
    private val subjects: List<Subject>, private val works: Boolean, private val words: Words, private val checks: Checks, private val game: Game,
    private val home: () -> Unit, private val whenSent: (Subject) -> Unit,
) : Page() {
    private var subject = subjects.last()
    private val faults = EnumSet.noneOf(Fault::class.java)
    private var isOpen = false

    /** What was sent; null until then. */
    private var sent: String? = null

    init {
        checks.begin()
    }

    override val title get() = if (works) words.works else words.fails
    override val hint get() = if (works) words.whenPressed else words.whenOnline
    override val note get() = "moru.gg"

    override fun back() = home()

    override fun width(m: Measures) = m.small

    private fun roomInside(m: Measures) = width(m) - 2 * m.line - 2 * m.padX - 2 * m.px(5.5f) - 2 * m.line

    /** How high the parts are depends on the texts, which only a painter can measure. */
    private var tall = 0f

    override fun height(m: Measures) = if (tall > 0) tall else 2 * m.padY + m.button + m.px(60)

    override fun bar(c: Controls, left: Float, right: Float, y: Float, height: Float) {
        if (subjects.size < 2) return
        val m = c.m
        val chip = m.smallButton - m.px(2)
        var at = right
        for (one in subjects.reversed()) {
            val name = if (one.thing.mod == null) words.modpack else c.painter.fit(one.thing.name, m.px(60), m.meta, isStrong = true)
            at -= c.buttonWidth(name, null, 3f)
            if (at < left) return
            if (c.button(name, null, at, y + middle(height, chip), if (one === subject) Dress.CHIP_ON else Dress.CHIP, height = chip) && sent == null) subject = one
            at -= m.px(2)
        }
    }

    override fun content(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        val m = c.m
        val left = x + m.padX
        val across = width - 2 * m.padX
        var top = y + m.padY
        if (!works) top = causes(c, left, top, across) + m.px(5)
        top = message(c, left, top, across) + m.px(5)

        val right = left + across
        if (sent == null) {
            val isOn = works || faults.isNotEmpty()
            val send = right - c.buttonWidth(words.send, Icon.SEND, 5f, m.body)
            if (c.button(words.send, Icon.SEND, send, top, Dress.SAGE, 5f, m.button, m.body, isOn) || isOn && c.keys.take(Key.ENTER)) {
                sent = text().also(checks::send)
                whenSent(subject)
            }
            val cancel = send - m.px(3) - c.buttonWidth(words.cancel, null, 5f, m.body)
            if (c.button(words.cancel, null, cancel, top, Dress.PLAIN, 5f, m.button, m.body)) home()
        } else {
            val close = right - c.buttonWidth(words.close, null, 5f, m.body)
            if (c.button(words.close, null, close, top, Dress.PLAIN, 5f, m.button, m.body) || c.keys.take(Key.ENTER)) home()
            val state = checks.state
            val said = words.sent(state)
            val color = when (state) {
                Checks.State.SENT -> Color.SAGE
                Checks.State.WAITING -> Color.CREAM
                Checks.State.REFUSED -> Color.DANGER
                else -> Color.MUTED
            }
            val at = close - m.px(5) - c.painter.width(said, m.body, isStrong = true)
            c.text(said, at, top + middle(m.button, m.body.line), m.body, color, isStrong = true)
            if (state == Checks.State.SENT) c.painter.icon(Icon.CHECK, at - m.px(8), top + middle(m.button, m.px(6)), m.px(6), color)
        }
        tall = top + m.button + m.padY - y
    }

    private fun causes(c: Controls, x: Float, y: Float, width: Float): Float {
        val m = c.m
        val gap = m.px(3)
        val high = round(m.button * 1.06f)
        val wide = round((width - gap) / 2)
        for ((i, fault) in Fault.values().withIndex()) {
            val left = if (i % 2 == 0) x else x + width - wide
            val top = y + i / 2 * (high + gap)
            val isOn = fault in faults
            val isOver = c.isOver(left, top, wide, high)
            c.painter.panel(left, top, wide, high, m.roundInside, if (isOn) Color.DANGER_SOFT else if (isOver) Color.SURFACE_2 else Color.SURFACE)
            c.painter.border(left, top, wide, high, m.roundInside, m.line, if (isOn) Color.DANGER_LINE else if (isOver) Color.LINE_STRONG else Color.LINE)
            c.text(words.fault(fault), left + m.px(4.5f), top + middle(high, m.body.line), m.body, if (isOn) Color.DANGER else if (isOver) Color.TEXT else Color.TEXT_2, isStrong = true)
            val box = m.px(6)
            val at = left + wide - m.px(4.5f) - box
            val corner = m.px(1.4f).toInt()
            if (isOn) {
                c.painter.panel(at, top + middle(high, box), box, box, corner, Color.DANGER)
                c.painter.icon(Icon.CHECK, at + middle(box, m.px(4.6f)), top + middle(high, m.px(4.6f)), m.px(4.6f), Color.ON_DANGER)
            } else {
                c.painter.border(at, top + middle(high, box), box, box, corner, m.line, Color.LINE_STRONG)
            }
            if (sent == null && c.isClicked(left, top, wide, high)) if (isOn) faults -= fault else faults += fault
        }
        return y + 2 * high + gap
    }

    /** What is about to be said, and below it what goes along. */
    private fun message(c: Controls, x: Float, y: Float, width: Float): Float {
        val m = c.m
        val room = roomInside(m)
        val saying = words.saying(subject.thing.name, words.author(subject.credit), works, faults.toList())
        val sentence = c.painter.wrap(saying, room, m.body, isStrong = true)
        val along = c.painter.wrap(words.alongWith(game.version, LOADERS.getValue(game.loader), About.VERSION), room, m.meta)
        val letters = if (isOpen) (sent ?: text()).lines() else emptyList()
        val line = round(m.meta.line * 0.95f)
        val box = if (isOpen) m.px(2) + 2 * m.px(3.5f) + letters.size * line else 0f
        val high = 2 * m.px(5) + sentence.size * m.body.line + m.px(2.5f) + along.size * m.meta.line + m.px(3.5f) + m.meta.line + box
        c.painter.panel(x, y, width, high, m.roundInside, Color.DEEP)
        c.painter.border(x, y, width, high, m.roundInside, m.line, Color.LINE_SOFT)

        val left = x + m.px(5.5f) + m.line
        var top = y + m.px(5)
        for (part in sentence) {
            c.text(part, left, top, m.body, if (works) Color.SAGE else if (faults.isEmpty()) Color.MUTED else Color.TEXT, isStrong = true)
            top += m.body.line
        }
        top += m.px(2.5f)
        for (part in along) {
            c.text(part, left, top, m.meta, Color.MUTED)
            top += m.meta.line
        }
        top += m.px(3.5f)
        val name = words.more(isOpen)
        val wide = c.painter.width(name, m.meta, isStrong = true)
        val isOver = c.isOver(left, top, wide, m.meta.line)
        c.text(name, left, top, m.meta, if (isOver) Color.CREAM_STRONG else Color.CREAM, isStrong = true)
        if (c.isClicked(left, top, wide, m.meta.line)) isOpen = !isOpen
        if (isOpen) letters(c, letters, left, top + m.meta.line + m.px(2), room, line)
        return y + high
    }

    private fun letters(c: Controls, letters: List<String>, x: Float, y: Float, width: Float, line: Float) {
        val m = c.m
        val high = 2 * m.px(3.5f) + letters.size * line
        c.painter.panel(x, y, width, high, m.px(1.6f).toInt(), Color.OUTLINE)
        c.painter.border(x, y, width, high, m.px(1.6f).toInt(), m.line, Color.LINE_SOFT)
        c.painter.within(x, y, width, high) {
            for ((i, text) in letters.withIndex()) {
                val (blank, name, value) = PARTS.matchEntire(text)!!.destructured
                val top = y + m.px(3.5f) + i * line
                val at = c.text(name, x + m.px(4) + blank.length * m.px(1.6f), top, m.meta, Color.CREAM)
                c.text(value, at, top, m.meta, if (value.startsWith("\"") || value.startsWith("[\"")) Color.SAGE else if (value[0].isLetter()) Color.DANGER else Color.TEXT_2)
            }
        }
    }

    private fun text() = checks.text(subject.credit, faults)

    private companion object {
        val LOADERS = Loader.values().associateWith { loader ->
            mapOf("NEOFORGE" to "NeoForge")[loader.name] ?: loader.name.lowercase().replaceFirstChar(Char::uppercase)
        }

        /** The blanks before it, the name of a value, and the rest. */
        val PARTS = Regex("( *)(\"\\w+\": )?(.*)")
    }
}
