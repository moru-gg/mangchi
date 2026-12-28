package gg.moru.mangchi.ui

import gg.moru.mangchi.core.TextRow
import gg.moru.mangchi.core.TextRows
import gg.moru.mangchi.core.Translator
import gg.moru.mangchi.core.Supply
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

internal class ScreenOrder {
    private var signature = 0
    var spots: List<Spot> = emptyList()
        private set

    fun update(drawn: List<Spot>) {
        var hash = 1
        for (spot in drawn) {
            hash = 31 * hash + spot.text.hashCode()
            hash = 31 * hash + spot.left.toBits() + spot.top.toBits() + spot.right.toBits() + spot.bottom.toBits()
        }
        if (hash == signature && drawn.size == spots.size) return
        signature = hash
        spots = drawn.filter { it.text.isNotBlank() && it.right > it.left && it.bottom > it.top }
            .sortedWith(compareBy<Spot> { it.top }.thenBy { it.left })
    }

    fun next(current: Spot?, backwards: Boolean): Spot? {
        if (spots.isEmpty()) return null
        val at = spots.indexOfFirst { it === current || current != null && it.text == current.text && it.left == current.left && it.top == current.top }
        val next = if (at < 0) { if (backwards) spots.lastIndex else 0 } else Math.floorMod(at + if (backwards) -1 else 1, spots.size)
        return spots[next]
    }
}

internal class CardPlace(val x: Float, val y: Float, val width: Float, val height: Float) {
    companion object {
        fun beside(m: Measures, spot: Spot, line: Spot = spot): CardPlace {
            val gap = m.px(5)
            val left = gap
            val top = m.px(28)
            val right = m.across - gap
            val bottom = m.down - m.px(26)
            val desiredWidth = m.px(205)
            val desiredHeight = min(m.px(206), bottom - top)
            val candidates = listOf(
                CardPlace(spot.right + gap, top, right - spot.right - gap, bottom - top),
                CardPlace(left, top, spot.left - gap - left, bottom - top),
                CardPlace(left, spot.bottom + gap, right - left, bottom - spot.bottom - gap),
                CardPlace(left, top, right - left, spot.top - gap - top),
            ).filter { it.width >= m.px(140) && it.height >= m.px(90) }
            val room = candidates.firstOrNull { it.width >= desiredWidth && it.height >= desiredHeight }
                ?: candidates.maxByOrNull { min(it.width, desiredWidth) * min(it.height, desiredHeight) }
            if (room == null) {
                val above = (line.top + line.bottom) / 2 >= m.down / 2
                val free = if (above) line.top - gap - top else bottom - line.bottom - gap
                val height = if (free >= m.px(80)) min(desiredHeight, free) else min(desiredHeight, (bottom - top) / 2)
                val y = if (above && free >= m.px(80)) top else bottom - height
                return CardPlace(left, round(y), right - left, round(height))
            }
            val width = min(room.width, desiredWidth)
            val height = min(room.height, desiredHeight)
            val x = spot.left.coerceIn(room.x, room.x + room.width - width)
            val y = spot.top.coerceIn(room.y, room.y + room.height - height)
            return CardPlace(round(x), round(y), round(width), round(height))
        }
    }
}

/** The game beneath it keeps running. Only the tooltip's mouse is held. */
internal class EditMode(
    faces: Typefaces, supply: Supply, private val words: Words, private val translator: Translator, editKey: Hotkey?,
    private val openList: Runnable, private val whenClosed: Runnable,
) : Overlay {
    private val mouse = Mouse()
    private val keys = Keyboard()
    private val c = Controls(Painter(faces), mouse, keys)
    private val rows = Later(translator.texts.rows())
    private val matched = Later<List<TextRow>>()
    private val editor = TextEditor(supply, translator, words)
    private val order = ScreenOrder()
    private val keyName = editKey?.name().orEmpty()
    private var picked: Spot? = null
    private var bounds: Spot? = null
    private var card: CardPlace? = null
    private var across = 0
    private var down = 0
    private var candidates: List<TextRow> = emptyList()
    private var candidate = 0
    private var otherText: String? = null
    private val chooseOther = ::nextCandidate
    private var closing = false
    private var first = true
    private var held = false
    private var canvas: Canvas? = null

    fun close() {
        if (canvas != null && picked != null) editor.input(c)
        editor.keep()
        closing = true
    }

    override fun frame(canvas: Canvas, mouseX: Float, mouseY: Float) {
        this.canvas = canvas
        if (closing) { canvas.hold(false); return canvas.close() }
        val m = Measures(canvas.pixelsAcross(), canvas.pixelsDown(), max(1, round(canvas.gameScale()).toInt()))
        c.m = m
        mouse.x = mouseX
        mouse.y = mouseY
        val painter = c.painter
        painter.begin(canvas)
        if (picked != null && candidates.isNotEmpty()) editor.input(c)
        rows.take()
        val drawn = canvas.spots()
        if (first) {
            first = false
            if (drawn.any { it.tooltip > 0 }) hold()
        }
        order.update(drawn)
        if (keys.take(Key.ESCAPE)) {
            if (picked != null) dismiss()
            else if (held) release()
            else close()
        }
        if (keys.take(Key.TAB)) order.next(picked, false)?.let(::pick)
        if (keys.take(Key.TAB, shift = true)) order.next(picked, true)?.let(::pick)
        if (matched.take()) {
            candidates = matched.value.orEmpty()
            candidate = 0
            otherText = if (candidates.size > 1) words.otherText(1, candidates.size) else null
            val all = rows.value
            if (all != null) candidates.firstOrNull()?.let { editor.choose(it, all) }
        }
        if (m.across != across || m.down != down) {
            across = m.across
            down = m.down
            card = bounds?.let { CardPlace.beside(m, it, picked ?: it) }
        }
        bar(c)
        val hovered = if (picked == null) drawn.asReversed().firstOrNull {
            mouseX >= it.left && mouseX < it.right && mouseY >= it.top && mouseY < it.bottom
        } else null
        val marked = picked ?: hovered
        if (marked != null) {
            painter.border(marked.left - m.line, marked.top - m.line, marked.right - marked.left + 2 * m.line,
                marked.bottom - marked.top + 2 * m.line, m.line.toInt(), m.line, if (picked != null) Color.SAGE else Color.CREAM)
        }
        if (hovered != null && c.isClicked(hovered.left, hovered.top, hovered.right - hovered.left, hovered.bottom - hovered.top)) pick(hovered)
        else if (!held && picked == null && c.isClicked(0f, m.px(28), m.across.toFloat(), m.down - m.px(54)) && drawn.any { it.tooltip > 0 }) hold()
        if (picked != null) drawCard(c)
        else if (rows.isBusy || rows.problem != null || order.spots.isEmpty()) {
            val text = if (rows.isBusy) words.loading else if (rows.problem != null) words.failedRead else words.noTexts
            val w = min(m.px(220), m.across - m.px(20))
            val x = middle(m.across.toFloat(), w)
            val y = middle(m.down.toFloat(), m.px(50))
            painter.panel(x, y, w, m.px(50), m.round, Color.PANEL)
            status(c, text, x, y, w, m.px(50))
        }
        if (keys.take(Key.Z, control = true)) translator.edits.undo()
        painter.end()
        mouse.next()
        keys.next()
        c.last?.invoke()
        c.last = null
    }

    private fun pick(spot: Spot) {
        editor.keep()
        picked = spot
        candidates = emptyList()
        hold()
        val group = if (spot.tooltip == 0) listOf(spot) else order.spots.filter { it.tooltip == spot.tooltip }
        bounds = Spot(spot.text, group.minOf { it.left }, group.minOf { it.top }, group.maxOf { it.right }, group.maxOf { it.bottom }, spot.tooltip)
        card = CardPlace.beside(c.m, bounds!!, spot)
        val near = group.map { it.text }
        val asked = translator.texts.asked(spot.tooltip > 0)
        matched.begin(translator.texts.rows().thenCombineAsync(asked) { all, keys -> all.find(spot.text, near, keys) })
    }

    private fun hold() {
        held = true
        canvas?.hold(true)
    }

    private fun release() {
        held = false
        canvas?.hold(false)
    }

    private fun dismiss() {
        editor.keep()
        picked = null
        bounds = null
        card = null
        candidates = emptyList()
        release()
    }

    private fun nextCandidate() {
        candidate = (candidate + 1) % candidates.size
        editor.choose(candidates[candidate], rows.value!!)
        otherText = words.otherText(candidate + 1, candidates.size)
    }

    private fun bar(c: Controls) {
        val m = c.m
        val width = m.across - m.px(16)
        val x = m.px(8)
        val y = m.px(5)
        c.painter.panel(x, y, width, m.px(18), m.roundInside, Color.PANEL)
        c.painter.border(x, y, width, m.px(18), m.roundInside, m.line, Color.SAGE_LINE)
        c.text(words.editMode, x + m.px(5), y + middle(m.px(18), m.body.line), m.body, Color.SAGE, true)
        val changed = words.changedTexts(translator.edits.all.size)
        c.text(changed, x + m.px(52), y + middle(m.px(18), m.meta.line), m.meta, Color.MUTED)
        val button = c.buttonWidth(words.textList, null, 3f)
        if (c.button(words.textList, null, x + width - m.px(4) - button, y + middle(m.px(18), m.smallButton), Dress.PLAIN)) {
            editor.keep()
            c.last = { openList.run() }
        }
        val hints = listOfNotNull(
            keyName.takeIf { it.isNotEmpty() }?.let { it to words.endMode },
            "Tab" to words.nextText, "Esc" to if (picked == null) words.leaveMode else words.closeCard, "Ctrl Z" to words.undo,
        )
        fun wide(of: List<Pair<String, String>>) = of.sumOf { (key, action) ->
            (c.keyWidth(key) + m.px(3) + c.painter.width(action, m.meta)).toDouble()
        }.toFloat() + (of.size - 1) * m.px(6) + m.px(12)
        val shown = if (m.across / m.unit < 560 || wide(hints) > m.across - m.px(16)) hints.take(2) else hints
        val hintWidth = round(wide(shown))
        val left = middle(m.across.toFloat(), hintWidth)
        val top = m.down - m.px(21)
        val height = m.px(16)
        c.painter.panel(left, top, hintWidth, height, m.roundInside, Color.DEEP)
        var at = left + m.px(6)
        for ((key, action) in shown) {
            at = c.key(key, at, top + middle(height, c.keyHeight)) + m.px(3)
            at = c.text(action, at, top + middle(height, m.meta.line), m.meta, Color.TEXT_2) + m.px(6)
        }
    }

    private fun drawCard(c: Controls) {
        val m = c.m
        val place = card ?: return
        val p = c.painter
        p.shadow(place.x, place.y + m.px(2), place.width, place.height, m.round, m.px(6).toInt(), 0x80_00_00_00.toInt())
        p.panel(place.x, place.y, place.width, place.height, m.round, Color.PANEL)
        p.border(place.x, place.y, place.width, place.height, m.round, m.line, Color.CREAM)
        p.within(place.x + m.line, place.y + m.line, place.width - 2 * m.line, place.height - 2 * m.line) {
            val error = when {
                matched.isBusy || rows.isBusy -> words.loading
                matched.problem != null || rows.problem != null -> words.failedRead
                candidates.isEmpty() -> words.noMatches
                else -> null
            }
            if (error != null) {
                status(c, error, place.x, place.y, place.width, place.height)
                if (c.button(words.retry, null, place.x + m.px(8), place.y + place.height - m.px(24), Dress.PLAIN)) picked?.let(::pick)
            } else {
                editor.paint(c, place.x, place.y, place.width, place.height, true, ::dismiss, {}, otherText, chooseOther)
            }
        }
    }

    override fun pressed(x: Float, y: Float, button: Int) { if (button == 0) mouse.press(x, y) }
    override fun released(x: Float, y: Float, button: Int) { if (button == 0) mouse.release() }
    override fun scrolled(x: Float, y: Float, lines: Float) = mouse.turn(lines)
    override fun key(key: Int, control: Boolean, shift: Boolean, alt: Boolean): Boolean {
        keys.press(Key.of(key) ?: return false, control, shift, alt)
        return true
    }
    override fun typed(codePoint: Int) = keys.type(codePoint)
    override fun composing(text: String) { keys.composing = text }
    override fun closed() { editor.keep(); release(); c.pictures.close(); whenClosed.run() }
}
