package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Game
import gg.moru.mangchi.core.Notices.Notice
import gg.moru.mangchi.core.Supply
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/** Waits until there is something to tell and shows it where it belongs. */
internal class Notifier(
    private val screens: Screens, private val supply: Supply, private val game: Game, private val hotkey: Hotkey?,
) : Glance {
    private var looked = 0L
    private var panel: NoticePanel? = null
    private var view: View? = null

    override fun draw(graphics: Any) {
        val panel = panel ?: return look()
        view?.draw(graphics)
        if (!panel.isOver) return
        view?.end()
        view = null
        this.panel = null
    }

    /** Hardly ever is there anything. */
    private fun look() {
        val now = System.nanoTime()
        if (now - looked < A_SECOND) return
        looked = now
        val notice = supply.notices.due() ?: return
        val faces = screens.typefaces() ?: return
        val shown = Shown(supply, game.folder, null, Words.of(supply.language)).apply { look() }
        val new = when (notice) {
            Notice.THERE -> ThereNotice(faces, shown, hotkey?.name())
            Notice.GOOD -> GoodNotice(faces, shown, supply.notices::askLater) { works -> screens.open(works) }
        }
        new.whenSeen = { supply.notices.end(notice) }
        view = screens.view(new)
        panel = new
    }

    override fun press() = panel?.press() == true

    private companion object {
        const val A_SECOND = 1_000_000_000L
    }
}

/** A small panel in the upper left. It comes in from the side, and only where it belongs. */
internal abstract class NoticePanel(faces: Typefaces, private val place: Canvas.Place, private val color: Int) : Overlay {
    protected open val stripe get() = color
    protected open val canShow get() = true
    private val mouse = Mouse()
    private val controls = Controls(Painter(faces), mouse, Keyboard())
    private var last = 0L

    /** From 0 to 1, how much of it is there. */
    private var there = 0f
    private var at = FloatArray(4)

    /** How long it was there, in milliseconds. */
    protected var time = 0f
        private set
    protected var isLeaving = false

    /** Whether there is nothing left to draw. */
    var isOver = false
        protected set

    /** Runs once, when nobody has to be told again. */
    var whenSeen: () -> Unit = {}

    protected abstract fun width(m: Measures): Float
    protected abstract fun height(m: Measures): Float
    protected abstract fun content(c: Controls, x: Float, y: Float, width: Float, height: Float)

    /** The player has gone somewhere else, after having had it before him. */
    protected open fun left() {}

    override fun frame(canvas: Canvas, mouseX: Float, mouseY: Float) {
        if (!canShow) { isOver = true; return }
        val now = System.nanoTime()
        // In a large pack the first frames of a world take seconds, in which nobody sees anything.
        val passed = if (last == 0L) 0f else min((now - last) / 1e6f, A_FRAME)
        last = now
        if (canvas.place() != place) {
            if (there > 0) left()
            there = 0f
            return
        }
        time += passed
        there = (there + if (isLeaving) -passed / LEAVING else passed / COMING).coerceIn(0f, 1f)
        if (isLeaving && there == 0f) {
            isOver = true
            return
        }
        val m = Measures(canvas.pixelsAcross(), canvas.pixelsDown(), max(1, round(canvas.gameScale()).toInt()))
        controls.m = m
        controls.areFrozen = isLeaving
        mouse.x = mouseX
        mouse.y = mouseY
        val part = ease(there)
        val x = m.px(5.5f) - round((1 - part) * m.px(16))
        val y = m.px(5.5f)
        at = floatArrayOf(x, y, width(m), height(m))
        val painter = controls.painter
        painter.begin(canvas)
        painter.presence = part
        panel(m, x, y, at[2], at[3])
        content(controls, x + m.px(6), y, at[2] - m.px(6), at[3])
        painter.end()
        mouse.next()
    }

    private fun panel(m: Measures, x: Float, y: Float, width: Float, height: Float) {
        val painter = controls.painter
        val line = m.line
        val round = m.px(3).toInt()
        val edge = m.px(1.5f)
        painter.shadow(x, y + m.px(3), width, height, round, m.px(8).toInt(), 0x80_00_00_00.toInt())
        painter.panel(x - line, y - line, width + 2 * line, height + 2 * line, round + line.toInt(), Color.OUTLINE)
        painter.panel(x, y, width, height, round, stripe)
        painter.panel(x + edge, y, width - edge, height, round, Color.LINE)
        painter.panel(x + edge, y + line, width - edge - line, height - 2 * line, round - line.toInt(), Color.PANEL)
    }

    /** @return whether the mouse is on it, which is what it was pressed on then */
    fun press(): Boolean {
        if (there == 0f || isLeaving || place == Canvas.Place.WORLD || !mouse.isOver(at[0], at[1], at[2], at[3])) return false
        mouse.press(mouse.x, mouse.y)
        mouse.release()
        return true
    }

    override fun pressed(x: Float, y: Float, button: Int) {}

    override fun released(x: Float, y: Float, button: Int) {}

    override fun closed() = controls.pictures.close()

    private companion object {
        const val COMING = 180f
        const val LEAVING = 140f
        /** The most that one counts for. */
        const val A_FRAME = 100f
    }
}

/** What there is, and which key leads to it. In the world, for five seconds, ten if it isn't F6. */
internal class ThereNotice(faces: Typefaces, private val shown: Shown, private val key: String?) :
    NoticePanel(faces, Canvas.Place.WORLD, Color.SAGE) {
    private val words = shown.words
    private val isMoved = key != null && key != "F6"
    private val stays = if (isMoved) 10_000f else 5_000f

    override val stripe get() = if (shown.isOn) Color.SAGE else Color.WARN
    override fun width(m: Measures) = m.px(164)

    private fun textHeight(m: Measures) = m.body.line + m.px(1) + m.meta.line + m.px(2)

    override fun height(m: Measures) = 2 * m.px(4.5f) + max(m.px(13), textHeight(m)) + m.px(1)

    override fun content(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        val m = c.m
        val pack = shown.modpack
        val icon = m.px(13)
        val room = height - m.px(1)
        val top = y + middle(room, icon)
        c.painter.panel(x, top, icon, icon, m.px(2.2f).toInt(), Color.DEEP)
        c.painter.border(x, top, icon, icon, m.px(2.2f).toInt(), m.line, Color.LINE_SOFT)
        c.painter.icon(Icon.HAMMER, x + middle(icon, m.px(8)), top + middle(icon, m.px(8)), m.px(8), Color.CREAM)

        val left = x + icon + m.px(4)
        val right = x + width - m.px(5)
        val first = y + middle(room, textHeight(m))
        val percent = if (shown.isOn) pack.percent?.let { "$it%" }.orEmpty() else ""
        val name = c.painter.fit(if (shown.isOn) pack.name else words.moruOff,
            right - left - m.px(2.5f) - c.painter.width(percent, m.body, isStrong = true), m.body, isStrong = true)
        val end = c.text(name, left, first, m.body, if (shown.isOn) Color.TEXT else Color.WARN, isStrong = true)
        c.text(percent, end + m.px(2.5f), first, m.body, Color.SAGE, isStrong = true)

        val second = first + m.body.line + m.px(1)
        val text = second + middle(m.meta.line + m.px(2), m.meta.line)
        var until = right
        if (key != null) {
            until = c.textFromRight(if (isMoved) words.keys else words.settings, right, text, m.meta, Color.MUTED) - m.px(2) - c.keyWidth(key)
            c.key(key, until, second + middle(m.meta.line + m.px(2), c.keyHeight))
            until -= m.px(3)
        }
        val about = if (shown.isOn) words.newsOf(shown.credit?.let(words::author), if (isMoved) 0 else shown.mods.size) else ""
        c.text(c.painter.fit(about, until - left, m.meta), left, text, m.meta, Color.MUTED)

        // As long as it stays.
        c.painter.fill(x - m.px(3), y + room - m.line, round(width * (1 - time / stays).coerceIn(0f, 1f)), m.px(1), stripe)
        if (time > stays && !isLeaving) {
            isLeaving = true
            whenSeen()
        }
    }
}

/** Whether the translation is any good. In the pause menu, where there is a mouse to answer with. */
internal class GoodNotice(
    faces: Typefaces, private val shown: Shown, private val later: () -> Unit, private val say: (Boolean) -> Unit,
) : NoticePanel(faces, Canvas.Place.PAUSE, Color.CREAM) {
    private val words = shown.words

    override val canShow get() = shown.isOn
    override fun width(m: Measures) = m.px(172)

    override fun height(m: Measures) = m.px(4) + m.meta.line + m.px(2.5f) + m.body.line + m.px(4) + m.smallButton + m.px(4.5f)

    override fun content(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        val m = c.m
        val right = x + width - m.px(5)
        var top = y + m.px(4)
        val hammer = m.px(6)
        c.painter.icon(Icon.HAMMER, x, top + middle(m.meta.line, hammer), hammer, Color.CREAM)
        val side = m.meta.line
        val close = right - side
        val isOver = c.isOver(close, top, side, side)
        c.painter.icon(Icon.CLOSE, close + middle(side, m.px(5)), top + middle(side, m.px(5)), m.px(5), if (isOver) Color.TEXT else Color.SUBTLE)
        val about = listOfNotNull(shown.modpack.name, shown.credit?.let(words::author)).joinToString(" · ")
        c.text(c.painter.fit(about, close - x - hammer - m.px(5), m.meta), x + hammer + m.px(2.5f), top, m.meta, Color.MUTED)
        if (c.isClicked(close, top, side, side)) end()

        top += m.meta.line + m.px(2.5f)
        c.text(words.good, x, top, m.body, Color.TEXT, isStrong = true)
        top += m.body.line + m.px(4)
        if (c.button(words.works, Icon.GOOD, x, top, Dress.GOOD, 4f)) answer(true)
        if (c.button(words.fails, Icon.FLAG, x + c.buttonWidth(words.works, Icon.GOOD, 4f) + m.px(2.5f), top, Dress.PLAIN, 4f)) answer(false)
        if (c.button(words.later, null, right - c.buttonWidth(words.later, null, 3f), top, Dress.BARE)) {
            isLeaving = true
            later()
        }
    }

    private fun answer(works: Boolean) {
        whenSeen()
        isOver = true
        say(works)
    }

    private fun end() {
        whenSeen()
        isLeaving = true
    }

    /** Who has had it before him and says nothing has said enough. */
    override fun left() {
        if (isLeaving || time < A_LOOK) return
        whenSeen()
        isOver = true
    }

    private companion object {
        const val A_LOOK = 2_000f
    }
}
