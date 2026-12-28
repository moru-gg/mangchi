package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Piece
import gg.moru.mangchi.core.PieceKind
import gg.moru.mangchi.core.Pieces
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/** Positions are between code points or whole tokens, never inside either. */
internal class FieldText(pieces: List<Piece>) {
    constructor(text: String) : this(Pieces.of(text))
    class Cell(val text: String, val token: Piece? = null)
    private class Before(val cells: List<Cell>, val caret: Int, val anchor: Int)
    private val cells = ArrayList<Cell>()
    private val history = ArrayList<Before>()
    var caret = 0
        private set
    var anchor = 0
        private set
    var turn = 0
        private set
    val all: List<Cell> get() = cells
    val start get() = min(caret, anchor)
    val end get() = max(caret, anchor)
    val canUndo get() = history.isNotEmpty()

    init {
        for (piece in pieces) {
            if (piece.kind == PieceKind.WORDS || piece.kind == PieceKind.BREAK && piece.text == "\n") addLetters(piece.text, cells)
            else cells += Cell(piece.text, piece)
        }
        caret = cells.size
        anchor = caret
    }

    fun text(): String {
        val pieces = ArrayList<Piece>()
        val words = StringBuilder()
        fun flush() {
            if (words.isNotEmpty()) {
                pieces += Piece(words.toString(), PieceKind.WORDS)
                words.setLength(0)
            }
        }
        for (cell in cells) {
            if (cell.token != null) { flush(); pieces += cell.token }
            else if (cell.text == "\n") { flush(); pieces += Piece("\n", PieceKind.BREAK) }
            else words.append(cell.text)
        }
        flush()
        return Pieces.join(pieces)
    }

    fun select(at: Int, extend: Boolean = false) {
        caret = at.coerceIn(0, cells.size)
        if (!extend) anchor = caret
    }

    fun move(by: Int, extend: Boolean = false) {
        select(if (!extend && anchor != caret) { if (by < 0) start else end } else caret + by, extend)
    }

    fun selectAll() { anchor = 0; caret = cells.size }

    fun selected(): String = cells.subList(start, end).joinToString("") { it.text }

    fun insert(text: String) {
        if (text.isEmpty()) return
        keep()
        val at = erase()
        val added = ArrayList<Cell>()
        addLetters(text.replace("\r\n", "\n").replace('\r', '\n'), added)
        cells.addAll(at, added)
        select(at + added.size)
        turn++
    }

    fun delete(backwards: Boolean) {
        if (start == end) {
            val at = if (backwards) caret - 1 else caret
            if (at !in cells.indices || cells[at].token != null) return
            keep()
            cells.removeAt(at)
            select(at)
        } else {
            if ((start until end).none { cells[it].token == null }) return
            keep()
            select(erase())
        }
        turn++
    }

    /** The chips in a selected range stay, even when its words are replaced. */
    private fun erase(): Int {
        val at = start
        for (i in end - 1 downTo at) if (cells[i].token == null) cells.removeAt(i)
        return at
    }

    fun moveToken(from: Int, to: Int) {
        if (from !in cells.indices || cells[from].token == null || to == from || to == from + 1) return
        keep()
        val cell = cells.removeAt(from)
        val at = (if (to > from) to - 1 else to).coerceIn(0, cells.size)
        cells.add(at, cell)
        select(at + 1)
        turn++
    }

    fun undo() {
        if (history.isEmpty()) return
        val before = history.removeAt(history.lastIndex)
        cells.clear()
        cells.addAll(before.cells)
        caret = before.caret
        anchor = before.anchor
        turn++
    }

    private fun keep() {
        if (history.size == 64) history.removeAt(0)
        history += Before(cells.toList(), caret, anchor)
    }

    private fun addLetters(text: String, to: MutableList<Cell>) {
        var at = 0
        while (at < text.length) {
            val next = at + Character.charCount(text.codePointAt(at))
            to += Cell(text.substring(at, next))
            at = next
        }
    }
}

internal class TextField(text: String, private val words: Words, source: String? = null) {
    val value = FieldText(if (source == null) Pieces.of(text) else Pieces.begin(source, text))
    var focused = true
    private class Place(val x: Float, val y: Float, val width: Float)
    private var places: List<Place> = emptyList()
    private var laidTurn = -1
    private var laidWidth = -1f
    private var laidUnit = -1
    private var line = 0f
    private var fullHeight = 0f
    private val scroll = Scroll()
    private var dragging = false
    private var token = -1
    private var pressedX = 0f
    private var pressedY = 0f
    private var followCaret = true

    fun paint(c: Controls, x: Float, y: Float, width: Float, height: Float, readOnly: Boolean = false) {
        val m = c.m
        val pad = if (readOnly) 0f else m.px(4)
        val room = (width - 2 * pad).coerceAtLeast(m.px(8))
        lay(c, room)
        val startTurn = value.turn
        val startCaret = value.caret
        if (!readOnly && !c.areFrozen && c.mouse.began) {
            focused = c.isOver(x, y, width, height)
            if (focused) {
                val localX = c.mouse.x - x - pad
                val localY = c.mouse.y - y - pad + scroll.at
                token = if (c.keys.shift) -1 else value.all.indices.firstOrNull { i ->
                    val at = places[i]
                    value.all[i].token != null && localX >= at.x && localX < at.x + at.width && localY >= at.y && localY < at.y + line
                } ?: -1
                val at = if (token >= 0) token else hit(localX, localY)
                value.select(at, c.keys.shift)
                dragging = true
                pressedX = c.mouse.x
                pressedY = c.mouse.y
            }
        }
        if (dragging) {
            val at = hit(c.mouse.x - x - pad, c.mouse.y - y - pad + scroll.at)
            if (token < 0) value.select(at, true)
            if (!c.mouse.isDown) {
                if (token >= 0 && abs(c.mouse.x - pressedX) + abs(c.mouse.y - pressedY) > m.px(2)) value.moveToken(token, at)
                dragging = false
                token = -1
            }
        }
        if (focused && !readOnly && !c.areFrozen) keyboard(c)
        lay(c, room)
        val hidden = max(0f, fullHeight - (height - 2 * pad))
        if (c.isOver(x, y, width, height)) scroll.at -= c.wheel() * line * Controls.ROWS_AT_ONCE
        if (!readOnly && (followCaret || startCaret != value.caret || startTurn != value.turn)) scroll.show(places[value.caret].y, line, height - 2 * pad)
        followCaret = false
        scroll.at = round(scroll.at.coerceIn(0f, hidden))
        if (!readOnly) {
            c.painter.panel(x, y, width, height, m.roundInside, Color.DEEP)
            c.painter.border(x, y, width, height, m.roundInside, m.line, if (focused) Color.CREAM else Color.LINE)
        }
        c.painter.within(x + pad, y + pad, room, height - 2 * pad) {
            for (i in value.all.indices) {
                val at = places[i]
                val top = y + pad + at.y - scroll.at
                if (top + line < y || top > y + height) continue
                val cell = value.all[i]
                val left = x + pad + at.x
                if (i in value.start until value.end) c.painter.fill(left, top, max(m.line, at.width), line, Color.CREAM_SOFT)
                if (cell.token != null) {
                    c.painter.panel(left, top + m.px(1), at.width - m.px(1), line - m.px(2), m.line.toInt(), Color.SAGE_SOFT)
                    c.painter.border(left, top + m.px(1), at.width - m.px(1), line - m.px(2), m.line.toInt(), m.line, Color.SAGE_LINE)
                    c.text(c.painter.fit(words.piece(cell.token), at.width - m.px(4), m.meta), left + m.px(2), top + middle(line, m.meta.line), m.meta, Color.SAGE)
                } else if (cell.text != "\n") c.text(cell.text, left, top + middle(line, m.body.line), m.body, Color.TEXT)
            }
            if (focused && !readOnly) {
                val caret = places[value.caret]
                val left = x + pad + caret.x
                val top = y + pad + caret.y - scroll.at
                if (c.keys.composing.isNotEmpty()) {
                    c.painter.fill(left, top, c.painter.width(c.keys.composing, m.body), line, Color.DEEP)
                    val end = c.text(c.keys.composing, left, top + middle(line, m.body.line), m.body, Color.TEXT)
                    c.painter.fill(left, top + line - m.line, end - left, m.line, Color.CREAM)
                } else if (System.nanoTime() / 530_000_000L % 2 == 0L) c.painter.fill(left, top + m.px(1), m.line, line - m.px(2), Color.CREAM)
                c.painter.canvas.writing(left, top, left + m.px(1), top + line)
            }
        }
        if (hidden > 0) c.bar(x + width, y + pad, height - 2 * pad, scroll, hidden)
    }

    fun height(c: Controls, width: Float): Float {
        lay(c, width)
        return fullHeight
    }

    fun input(c: Controls) {
        if (!focused || c.areFrozen) return
        lay(c, laidWidth.coerceAtLeast(c.m.px(8)))
        val caret = value.caret
        val turn = value.turn
        keyboard(c)
        if (value.caret != caret || value.turn != turn) followCaret = true
    }

    private fun keyboard(c: Controls) {
        val keys = c.keys
        if (keys.take(Key.A, control = true)) value.selectAll()
        if (keys.take(Key.C, control = true)) c.painter.canvas.clipboard(value.selected())
        if (keys.take(Key.X, control = true)) {
            c.painter.canvas.clipboard(value.selected())
            value.delete(false)
        }
        if (keys.take(Key.V, control = true)) value.insert(c.painter.canvas.clipboard())
        if (value.canUndo && keys.take(Key.Z, control = true)) value.undo()
        for (shift in listOf(false, true)) {
            while (keys.take(Key.LEFT, shift = shift)) value.move(-1, shift)
            while (keys.take(Key.RIGHT, shift = shift)) value.move(1, shift)
            for ((key, step) in listOf(Key.UP to -1, Key.DOWN to 1)) {
                while (keys.take(key, shift = shift)) {
                    val at = places[value.caret.coerceAtMost(places.lastIndex)]
                    value.select(hit(at.x, at.y + step * line + line / 2), shift)
                }
            }
            if (keys.take(Key.HOME, shift = shift)) value.select(hit(0f, places[value.caret].y + line / 2), shift)
            if (keys.take(Key.END, shift = shift)) value.select(hit(Float.MAX_VALUE, places[value.caret].y + line / 2), shift)
            if (keys.take(Key.HOME, control = true, shift = shift)) value.select(0, shift)
            if (keys.take(Key.END, control = true, shift = shift)) value.select(value.all.size, shift)
        }
        while (keys.take(Key.BACKSPACE)) value.delete(true)
        while (keys.take(Key.DELETE)) value.delete(false)
        value.insert(keys.text())
        if (keys.take(Key.ENTER, shift = true)) value.insert("\n")
    }

    private fun lay(c: Controls, width: Float) {
        if (laidTurn == value.turn && laidWidth == width && laidUnit == c.m.unit) return
        laidTurn = value.turn
        laidWidth = width
        laidUnit = c.m.unit
        val m = c.m
        line = m.body.line + m.px(3)
        val next = ArrayList<Place>(value.all.size + 1)
        var x = 0f
        var y = 0f
        for (cell in value.all) {
            val wide = when {
                cell.token != null -> min(width, round(c.painter.width(words.piece(cell.token), m.meta)) + m.px(5))
                cell.text == "\n" -> m.line
                else -> c.painter.width(cell.text, m.body)
            }
            if (x > 0 && x + wide > width) { x = 0f; y += line }
            next += Place(round(x), y, round(wide))
            if (cell.text == "\n") { x = 0f; y += line } else x += wide
        }
        if (x >= width) { x = 0f; y += line }
        next += Place(round(x), y, m.line)
        places = next
        fullHeight = y + line
    }

    private fun hit(x: Float, y: Float): Int {
        var last = 0
        for (i in places.indices) {
            val at = places[i]
            if (at.y > y) return if (value.all.getOrNull(last)?.text == "\n") last else i
            last = i
            if (y < at.y + line && x < at.x + at.width / 2) return i
        }
        return last
    }
}
