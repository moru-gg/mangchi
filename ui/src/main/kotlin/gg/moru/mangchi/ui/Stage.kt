package gg.moru.mangchi.ui

import gg.moru.mangchi.core.About
import gg.moru.mangchi.ui.Painter.Square
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round

/** A screen: what is between the bar above and the line below, and what it has to say in both. */
internal abstract class Page {
    abstract fun width(m: Measures): Float

    /** Of all of it, when it needs less than there is. */
    abstract fun height(m: Measures): Float

    /** Whether it is the large kind, that a small one grows into. */
    open val isLarge = false

    /** Between what is on the left of the bar and what is on its right. */
    open fun bar(c: Controls, left: Float, right: Float, y: Float, height: Float) {}

    abstract fun content(c: Controls, x: Float, y: Float, width: Float, height: Float)
    open fun input(c: Controls) {}

    /** What stands in the place of our name, with a way back; null for our name. */
    open val title: String? get() = null
    open val backLabel: String? get() = null
    open fun back() {}

    /** On the left of the line below, in the place of the keys. */
    open val hint: String? get() = null

    /** On the right of it. */
    open val note: String get() = ""
    open val noteColor: Int get() = Color.SUBTLE
    open val hasArrows = false
    open fun footer(c: Controls, x: Float, y: Float, width: Float, height: Float): Boolean = false

    /** @return whether there was something to leave before the whole of it */
    open fun leave(): Boolean = false
    open fun closed() {}
    open val isAvailable: Boolean get() = true
}

/** `0.1.0`, and in a build before the release also which one it is: `0.1.0 · 1a2b3c4`. */
internal val VERSION = listOf(About.VERSION, About.COMMIT).filter { it.isNotEmpty() }.joinToString(" · ")

/** Fast at first and slower to the end. */
internal fun ease(t: Float) = 1 - (1 - t.coerceIn(0f, 1f)).pow(4)

/** A key while somebody may change it. To ask the game for its name in every frame would take too long. */
internal class KeyChoice(private val hotkey: Hotkey) {
    var name: String? = hotkey.name()
        private set

    /** What else the game does with it. */
    var other: String? = hotkey.other()
        private set

    /** Whether the next one that is pressed is to be it. */
    var isWaiting = false

    fun take(key: Int, isShifted: Boolean) {
        isWaiting = key != Key.ESCAPE.code && !hotkey.take(key, isShifted)
        refresh()
    }

    fun refresh() {
        name = hotkey.name()
        other = hotkey.other()
    }
}

/** The panel over the game: opens, turns from one page into another, and closes. */
internal class Stage(
    faces: Typefaces, private val words: Words, private val choice: KeyChoice?, private val typingKey: KeyChoice, first: Page,
    private val editKey: KeyChoice? = null, private val whenClosed: () -> Unit,
) : Overlay {
    /** How long it takes, in milliseconds: until the old is gone, until the panel is in place, and from when the new comes. */
    private class Move(val from: Page, val all: Float, val gone: Float, val placed: Float, val new: Float) {
        val began = System.nanoTime()
        val time get() = (System.nanoTime() - began) / 1e6f
    }

    private class Place(val x: Float, val y: Float, val width: Float, val height: Float)

    private val mouse = Mouse()
    private val keys = Keyboard()
    private val controls = Controls(Painter(faces), mouse, keys)
    private var page = first
    private var move: Move? = null

    private var openedAt = System.nanoTime()
    private var closingAt = 0L
    private var hasFrame = false

    /** Whether the next key is one that somebody chooses, whatever it does otherwise. */
    val isWaiting get() = waiting != null
    private val waiting get() = listOfNotNull(choice, typingKey, editKey).find { it.isWaiting }

    fun go(to: Page) {
        if (!to.isAvailable) return
        waiting?.isWaiting = false
        page.closed()
        move = Move(page, 160f, 50f, 160f, 50f)
        page = to
    }

    override fun frame(canvas: Canvas, mouseX: Float, mouseY: Float) {
        if (!page.isAvailable) {
            close()
            return canvas.close()
        }
        val now = System.nanoTime()
        val there = presence(now)
        if (closingAt != 0L && there <= 0f) return canvas.close()
        if (move?.let { it.time >= it.all } == true) move = null
        val m = Measures(canvas.pixelsAcross(), canvas.pixelsDown(), max(1, round(canvas.gameScale()).toInt()))
        controls.m = m
        controls.areFrozen = closingAt != 0L || move != null
        mouse.x = mouseX
        mouse.y = mouseY
        val painter = controls.painter
        painter.begin(canvas)
        hasFrame = true
        if (!controls.areFrozen) {
            page.input(controls)
            if (keys.take(Key.ESCAPE) && !page.leave()) close()
        }
        painter.presence = min(1f, there * 1.15f)
        painter.fill(0f, 0f, m.across.toFloat(), m.down.toFloat(), Color.DIM)
        painter.presence = there
        panel(m, round((1 - there) * m.px(if (closingAt == 0L) 8 else 6)))
        painter.end()
        mouse.next()
        keys.next()
        controls.last?.invoke()
        controls.last = null
    }

    /** From 0 to 1 when it opens and back when it closes. */
    private fun presence(now: Long): Float {
        if (closingAt != 0L) return 1 - ease((now - closingAt) / CLOSING)
        return ease((now - openedAt) / OPENING)
    }

    private fun place(m: Measures, of: Page): Place {
        val width = of.width(m)
        val height = min(of.height(m) + m.bar + m.foot + 2 * m.line, m.down - m.px(8))
        return Place(middle(m.across.toFloat(), width), middle(m.down.toFloat(), height), width, height)
    }

    private fun panel(m: Measures, moved: Float) {
        val move = move
        val to = place(m, page)
        val at = if (move == null) to else {
            val from = place(m, move.from)
            val t = ease(move.time / move.placed)
            fun between(a: Float, b: Float) = round(a + (b - a) * t)
            Place(between(from.x, to.x), between(from.y, to.y), between(from.width, to.width), between(from.height, to.height))
        }
        frame(m, at.x, at.y + moved, at.width, at.height)
        if (move == null) return inside(m, page, at, moved, 0f)
        controls.painter.faded(1 - (move.time / move.gone).coerceIn(0f, 1f)) { inside(m, move.from, at, moved, 0f) }
        val new = ease((move.time - move.new) / (move.all - move.new))
        controls.painter.faded(new) { inside(m, page, at, moved, if (page.isLarge) round((1 - new) * m.px(4)) else 0f) }
    }

    /** All of the panel that is the same whatever is shown in it. */
    private fun frame(m: Measures, x: Float, y: Float, width: Float, height: Float) {
        val painter = controls.painter
        val line = m.line
        painter.shadow(x, y + m.px(6), width, height, m.round, m.px(12).toInt(), 0x8C_00_00_00.toInt())
        painter.panel(x - line, y - line, width + 2 * line, height + 2 * line, m.round + line.toInt(), Color.OUTLINE)
        painter.panel(x, y, width, height, m.round, Color.PANEL)

        val inX = x + line
        val inWidth = width - 2 * line
        val inside = m.round - line.toInt()
        controls.shade(inX, y + line, inWidth, m.bar, inside, 0xFF_26_25_21.toInt(), 0xFF_1E_1D_1A.toInt())
        painter.fill(inX, y + line + m.bar - line, inWidth, line, Color.LINE_SOFT)
        val bottom = y + height - line - m.foot
        painter.panel(inX, bottom, inWidth, m.foot, inside, Color.DEEP, Square.ABOVE)
        painter.fill(inX, bottom, inWidth, line, Color.LINE_SOFT)
        painter.border(x, y, width, height, m.round, line, Color.LINE, above = Color.LINE_TOP)
        if (isNamed) name(m, inX, y + line, m.bar - line)
        val close = closeAt(m, inX, inWidth)
        if (controls.button("Esc", Icon.CLOSE, close, y + line + middle(m.bar - line, m.smallButton), Dress.PLAIN, iconFirst = false)) close()
    }

    /** Whether our name stays where it is, whatever else moves. */
    private val isNamed get() = page.title == null && move?.from?.title == null

    private fun name(m: Measures, x: Float, y: Float, height: Float) {
        val top = y + middle(height, m.icon)
        val at = x + m.padX
        controls.painter.panel(at, top, m.icon, m.icon, m.px(2).toInt(), Color.SURFACE)
        controls.painter.border(at, top, m.icon, m.icon, m.px(2).toInt(), m.line, Color.LINE)
        val hammer = round(m.icon * 0.62f)
        controls.painter.icon(Icon.HAMMER, at + middle(m.icon, hammer), top + middle(m.icon, hammer), hammer, Color.CREAM)
        controls.text(words.us, at + m.icon + m.px(3), y + middle(height, m.head.line), m.head, Color.TEXT, isStrong = true)
    }

    /** @return where the title ends */
    private fun title(m: Measures, of: Page, title: String, x: Float, y: Float, height: Float): Float {
        val left = x + m.padX - m.px(3)
        val back = of.backLabel ?: words.home
        if (controls.button(back, Icon.LEFT, left, y + middle(height, m.smallButton), Dress.BARE)) of.back()
        val at = left + controls.buttonWidth(back, Icon.LEFT, 3f) + m.px(2)
        return controls.text(title, at, y + middle(height, m.head.line), m.head, Color.TEXT, isStrong = true)
    }

    private fun closeAt(m: Measures, x: Float, width: Float) = x + width - round(m.padX * 0.8f) - controls.buttonWidth("Esc", Icon.CLOSE, 3f)

    private fun foot(m: Measures, page: Page, x: Float, y: Float, height: Float) {
        val text = y + middle(height, m.meta.line)
        page.hint?.let {
            controls.text(it, x + m.padX, text, m.meta, Color.SUBTLE)
            return
        }
        val key = y + middle(height, controls.keyHeight)
        var at = x + m.padX
        choice?.name?.let { name ->
            at = round(controls.text(words.keys, controls.key(name, at, key) + m.px(3), text, m.meta, Color.SUBTLE)) + m.px(4)
        }
        if (page.hasArrows) controls.text(words.arrows, controls.key("↑↓", at, key) + m.px(3), text, m.meta, Color.SUBTLE)
    }

    /** What belongs to [of], in a panel that may be on its way to another size. */
    private fun inside(m: Measures, of: Page, at: Place, moved: Float, below: Float) {
        val line = m.line
        val x = at.x + line
        val y = at.y + moved + line
        val width = at.width - 2 * line
        val end = at.y + moved + at.height - line - m.foot
        val title = of.title
        val name = if (title != null) title(m, of, title, x, y, m.bar - line) else {
            if (!isNamed) name(m, x, y, m.bar - line)
            x + m.padX + m.icon + m.px(3) + round(controls.painter.width(words.us, m.head, isStrong = true))
        }
        of.bar(controls, round(name) + m.px(3), closeAt(m, x, width) - m.px(2.5f), y, m.bar - line)
        val own = of.width(m) - 2 * line
        controls.painter.within(x, y + m.bar, width, end - y - m.bar) {
            val room = if (move == null) end - y - m.bar else place(m, of).height - 2 * line - m.bar - m.foot
            of.content(controls, x + round((width - own) / 2), y + m.bar + below, own, room)
        }
        if (!of.footer(controls, x, end + line, width, m.foot - line)) {
            foot(m, of, x, end + line, m.foot - line)
            controls.textFromRight(of.note, x + width - m.padX, end + line + middle(m.foot - line, m.meta.line), m.meta, of.noteColor)
        }
    }

    fun close() {
        if (closingAt == 0L) {
            if (hasFrame) page.input(controls)
            closingAt = System.nanoTime()
        }
    }

    override fun pressed(x: Float, y: Float, button: Int) {
        waiting?.isWaiting = false
        if (button == 0) mouse.press(x, y)
    }

    override fun released(x: Float, y: Float, button: Int) {
        if (button == 0) mouse.release()
    }

    override fun scrolled(x: Float, y: Float, lines: Float) = mouse.turn(lines)

    override fun key(key: Int, control: Boolean, shift: Boolean, alt: Boolean): Boolean {
        waiting?.let {
            it.take(key, shift)
            return true
        }
        val known = Key.of(key) ?: return false
        settle()
        keys.press(known, control, shift, alt)
        return true
    }

    private fun settle() {
        openedAt = 0
        move = null
    }

    override fun typed(codePoint: Int) {
        settle()
        keys.type(codePoint)
    }

    override fun composing(text: String) {
        if (text.isNotEmpty()) settle()
        keys.composing = text
    }

    override fun closed() {
        page.closed()
        controls.pictures.close()
        whenClosed()
    }

    private companion object {
        const val OPENING = 160e6f
        const val CLOSING = 120e6f
    }
}
