package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Draft
import gg.moru.mangchi.core.Pieces
import gg.moru.mangchi.core.TextRow
import gg.moru.mangchi.core.TextRows
import gg.moru.mangchi.core.Translator
import gg.moru.mangchi.core.Supply
import kotlin.math.max
import kotlin.math.round

/** One editor is shared by the list and the card over the game. */
internal class TextEditor(private val supply: Supply, private val translator: Translator, private val words: Words) {
    var row: TextRow? = null
        private set
    var field: TextField? = null
        private set
    private var rows: TextRows? = null
    private var same: List<TextRow> = emptyList()
    private var all = false
    private var draftTurn = -1
    private var error: String? = null
    private var source: TextField? = null
    private var current: TextField? = null
    private var turn = -1
    private val bodyAt = Scroll()
    private var revealField = true

    fun choose(row: TextRow, rows: TextRows) {
        keep()
        this.rows = rows
        this.row = row
        same = rows.same(row)
        all = false
        error = null
        val draft = translator.edits.draft?.takeIf { it.key == row.key }
        field = TextField(draft?.text ?: row.shown, words, row.source)
        source = TextField(row.source, words)
        current = TextField(row.shown, words)
        draftTurn = field!!.value.turn
        turn = translator.edits.turn
        revealField = true
    }

    fun input(c: Controls) {
        field?.input(c)
        keep()
    }

    fun keep() {
        val row = row ?: return
        val field = field ?: return
        if (field.value.turn != draftTurn) {
            translator.edits.draft = Draft(row.key, field.value.text())
            draftTurn = field.value.turn
        }
    }

    fun apply(): Boolean {
        val chosen = row ?: return false
        val field = field ?: return false
        val ready = translator.texts.rows()
        if (!ready.isDone || ready.isCompletedExceptionally) {
            error = if (ready.isDone) words.failedRead else words.loading
            return false
        }
        val latest = ready.join()
        val now = latest[chosen.key]
        keep()
        if (now == null || now.source != chosen.source) {
            error = words.staleSource
            return false
        }
        val text = field.value.text()
        val unlike = Pieces.unlike(now.source, text)
        if (unlike != null) {
            error = listOfNotNull(
                unlike.missing.takeIf { it.isNotEmpty() }?.let { words.tokenMissing + ": " + it.joinToString(" · ", transform = words::piece) },
                unlike.tooMany.takeIf { it.isNotEmpty() }?.let { words.tokenExtra + ": " + it.joinToString(" · ", transform = words::piece) },
            ).joinToString(" · ")
            return false
        }
        try {
            translator.edits.put(if (all) latest.same(now) else listOf(now), text)
        } catch (unfit: gg.moru.mangchi.core.Unfit) {
            error = words.tokenError
            return false
        }
        translator.edits.draft = null
        draftTurn = field.value.turn
        rows = latest
        row = latest[now.key] ?: now
        current = TextField(text, words)
        turn = translator.edits.turn
        error = null
        return true
    }

    fun undo() {
        translator.edits.undo()
        val row = row ?: return
        val rows = rows ?: return
        translator.edits.draft = null
        draftTurn = field?.value?.turn ?: -1
        rows[row.key]?.let { choose(it, rows) }
    }

    fun paint(
        c: Controls, x: Float, y: Float, width: Float, height: Float, inGame: Boolean, next: () -> Unit, previous: () -> Unit,
        other: String? = null, chooseOther: (() -> Unit)? = null,
    ) {
        val row = row ?: return status(c, words.chooseText, x, y, width, height)
        val m = c.m
        val pad = m.px(7)
        val inside = width - 2 * pad
        val head = m.px(if (other == null) 31 else 35)
        c.text(words.editText, x + pad, y + m.px(5), m.head, Color.TEXT, true)
        val place = words.modName(supply, row.mod) + " · " + words.kind(row.kind)
        val otherWidth = if (other == null) 0f else c.buttonWidth(other, Icon.RIGHT, 3f)
        val metaY = y + m.px(6) + m.head.line
        c.text(c.painter.fit(place, inside - otherWidth - m.px(3), m.meta), x + pad,
            metaY + if (other == null) 0f else middle(m.smallButton, m.meta.line), m.meta, Color.MUTED)
        if (other != null && chooseOther != null && c.button(other, Icon.RIGHT, x + width - pad - otherWidth, metaY, Dress.BARE, iconFirst = false)) c.last = chooseOther
        c.painter.fill(x, y + head, width, m.line, Color.LINE_SOFT)
        val foot = m.px(24)
        val scope = if (same.size > 1) m.px(20) else 0f
        val errorHeight = if (error != null) m.px(20) else 0f
        val bottom = y + height - foot
        val bodyHeight = height - head - foot - scope - errorHeight - m.px(6)
        val bodyTop = y + head + m.px(5)
        val room = (bottom - scope - errorHeight - m.px(5) - bodyTop).coerceAtLeast(m.line)
        val label = m.meta.line + m.px(2)
        val sourceHeight = round(source!!.height(c, inside).coerceAtMost(max(m.body.line, bodyHeight * 0.23f)))
        val currentHeight = round(current!!.height(c, inside).coerceAtMost(max(m.body.line, bodyHeight * 0.23f)))
        val beforeField = 3 * label + sourceHeight + currentHeight + m.px(6)
        val fieldHeight = max(m.px(28), room - beforeField)
        val hidden = max(0f, beforeField + fieldHeight - room)
        if (revealField) { bodyAt.at = hidden; revealField = false }
        if (hidden > 0 && c.isOver(x + pad, bodyTop, inside, room)) bodyAt.at -= c.wheel() * m.px(18)
        bodyAt.at = round(bodyAt.at.coerceIn(0f, hidden))
        c.painter.within(x + pad, bodyTop, inside, room) {
            var top = bodyTop - bodyAt.at
            c.text(words.original, x + pad, top, m.meta, Color.MUTED)
            top += label
            source!!.paint(c, x + pad, top, inside, sourceHeight, readOnly = true)
            top += sourceHeight + m.px(3)
            c.text(words.currentText, x + pad, top, m.meta, Color.MUTED)
            top += label
            current!!.paint(c, x + pad, top, inside, currentHeight, readOnly = true)
            top += currentHeight + m.px(3)
            c.text(words.newText, x + pad, top, m.meta, Color.MUTED)
            top += label
            field!!.paint(c, x + pad, top, inside, fieldHeight)
        }
        if (hidden > 0) c.bar(x + width - m.line, bodyTop, room, bodyAt, hidden)
        keep()
        if (c.keys.take(Key.Z, control = true)) undo()
        if (translator.edits.turn != turn) {
            turn = translator.edits.turn
            rows?.get(row.key)?.let { current = TextField(it.shown, words) }
        }
        if (same.size > 1) {
            val scopeY = bottom - scope
            c.painter.fill(x, scopeY, width, m.line, Color.LINE_SOFT)
            var at = x + pad
            for ((isAll, labelText) in listOf(false to words.hereOnly, true to words.everywhere(same.size))) {
                if (c.button(labelText, null, at, scopeY + m.px(3), if (all == isAll) Dress.CHIP_ON else Dress.CHIP)) all = isAll
                at += c.buttonWidth(labelText, null, 3f) + m.px(3)
            }
        }
        error?.let { status(c, it, x + pad, bottom - scope - errorHeight, inside, errorHeight, Color.DANGER) }
        c.painter.fill(x, bottom, width, m.line, Color.LINE_SOFT)
        val buttonY = bottom + middle(foot, m.button)
        if (inGame) {
            if (c.button(words.undo, Icon.RESET, x + pad, buttonY, Dress.PLAIN, 3f, m.button, isOn = translator.edits.canUndo)) undo()
        } else if (c.button(words.previous, Icon.LEFT, x + pad, buttonY, Dress.PLAIN, 3f, m.button)) previous()
        val save = if (inGame) words.saveText else words.saveNext
        val wide = c.buttonWidth(save, if (inGame) null else Icon.RIGHT, 4f, m.body)
        val pressed = c.button(save, if (inGame) null else Icon.RIGHT, x + width - pad - wide, buttonY, Dress.SAGE, 4f, m.button, m.body)
        if (pressed || c.keys.take(Key.ENTER, control = !inGame)) if (apply()) next()
    }
}
