package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Edit
import gg.moru.mangchi.core.TextKind
import gg.moru.mangchi.core.TextRow
import gg.moru.mangchi.core.TextRows
import gg.moru.mangchi.core.Translator
import gg.moru.mangchi.core.Supply
import gg.moru.mangchi.core.Switch
import java.util.concurrent.CompletableFuture
import kotlin.math.round

internal class TextList(
    private val supply: Supply, private val translator: Translator, words: Words, private val available: () -> Boolean,
    private val save: () -> Unit, private val saves: () -> Unit, home: () -> Unit,
) : WorkPage(words, home, wide = true) {
    private enum class Filter { ALL, UNTRANSLATED, MINE }
    private class Mod(val name: String, val left: Int)
    private class Found(
        val rows: List<TextRow>, val mods: List<Mod>, val left: Int, val untranslated: IntArray, val selected: Int, val resting: Map<String, Edit>,
    )
    private val read = Later(translator.texts.rows())
    private var knownRows: TextRows? = null
    private val search = Later<Found>()
    private val editor = TextEditor(supply, translator, words)
    private var shown: Found? = null
    private var query = ""
    private var filter = Filter.ALL
    private var mod: String? = null
    private var searchFocused = true
    private var modOpen = false
    private val scroll = Scroll()
    private val modsAt = Scroll()
    private var wanted = 0
    private var asked = -1
    private var searched = -1
    private var changedAt = 0L
    private var editsTurn = -1
    private var selected = -1
    private var listRoom = 0f
    private var rowHeight = 0f
    private var restingKey: String? = null
    private var restingSource: TextField? = null
    private var restingText: TextField? = null

    override val isAvailable get() = available()
    override val title get() = words.textList
    override val hint get() = if (supply.isOn(Switch.MORU)) words.changedTexts(translator.edits.all.size) else null
    override val note get() = if (supply.isOn(Switch.MORU)) "Ctrl Enter ${words.saveNext} · Alt ↑↓ ${words.untranslated} · Ctrl F ${words.find} · Ctrl S ${words.save}" else ""
    override fun closed() = editor.keep()
    override fun input(c: Controls) {
        if (!supply.isOn(Switch.MORU)) return
        if (c.keys.take(Key.F, control = true)) { searchFocused = true; editor.field?.focused = false }
        if (!searchFocused && read.problem == null && search.problem == null && shown?.resting?.containsKey(editor.row?.key) != true) editor.input(c)
    }

    override fun bar(c: Controls, left: Float, right: Float, y: Float, height: Float) {
        if (!supply.isOn(Switch.MORU)) return
        var at = right
        for ((label, action) in listOf(words.load to saves, words.save to save)) {
            at -= c.buttonWidth(label, null, 3f)
            if (at < left) continue
            if (c.button(label, null, at, y + middle(height, c.m.smallButton), Dress.PLAIN)) { editor.keep(); action() }
            at -= c.m.px(3)
        }
    }

    private fun change() { wanted++; changedAt = System.nanoTime(); scroll.at = 0f }

    private fun look() {
        if (!read.isBusy && read.problem == null) read.begin(translator.texts.rows())
        if (read.take() && read.value !== knownRows) {
            knownRows = read.value
            change()
        }
        if (editsTurn != translator.edits.turn) { editsTurn = translator.edits.turn; change() }
        if (search.take() && asked == wanted) {
            searched = asked
            if (search.problem != null) return
            shown = search.value
            selected = shown?.selected ?: -1
            if (selected < 0 && shown?.rows?.isNotEmpty() == true) select(0, focus = !searchFocused)
        }
        if (read.value != null && !search.isBusy && searched != wanted && System.nanoTime() - changedAt >= 70_000_000L) {
            val rows = read.value!!
            val query = query.trim()
            val filter = filter
            val mod = mod
            val edits = translator.edits.all
            val chosen = editor.row?.key
            asked = wanted
            search.begin(CompletableFuture.supplyAsync {
                val mine = edits.mapTo(HashSet()) { it.key }
                val resting = edits.filter { rows[it.key]?.source != it.source }.associateBy { it.key }
                val all = rows.all
                val counts = linkedMapOf<String, Int>()
                var left = 0
                var selected = -1
                val found = ArrayList<TextRow>()
                val untranslated = ArrayList<Int>()
                for (row in all) {
                    val undone = !row.isTranslated && (row.key !in mine || row.key in resting)
                    counts[row.mod] = (counts[row.mod] ?: 0) + if (undone) 1 else 0
                    if (undone) left++
                    if (mod != null && row.mod != mod) continue
                    if (filter == Filter.UNTRANSLATED && !undone || filter == Filter.MINE && row.key !in mine) continue
                    if (query.isNotEmpty() && !row.source.contains(query, true) && !row.shown.contains(query, true) &&
                        resting[row.key]?.text?.contains(query, true) != true) continue
                    if (undone) untranslated += found.size
                    if (row.key == chosen) selected = found.size
                    found += row
                }
                if (filter != Filter.UNTRANSLATED) for (edit in resting.values) {
                    if (rows[edit.key] != null || mod != null && mod != edit.mod) continue
                    if (query.isNotEmpty() && !edit.source.contains(query, true) && !edit.text.contains(query, true)) continue
                    if (edit.key == chosen) selected = found.size
                    found += TextRow(edit.key, edit.mod, TextKind.OTHER, edit.source, edit.text, true, null)
                    counts.putIfAbsent(edit.mod, 0)
                }
                Found(found, counts.entries.sortedBy { it.key }.map { Mod(it.key, it.value) }, left, untranslated.toIntArray(), selected, resting)
            })
        }
    }

    override fun content(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        if (!isAvailable) return
        if (!supply.isOn(Switch.MORU)) return moruOff(c, words, x, y, width, height) { supply.turn(Switch.MORU, true) }
        look()
        val m = c.m
        if (searchFocused && shown?.rows?.isNotEmpty() == true && c.keys.take(Key.ENTER)) {
            searchFocused = false
            editor.field?.focused = true
        }
        if (c.keys.take(Key.S, control = true)) { editor.keep(); save() }
        if (c.keys.take(Key.DOWN, alt = true)) untranslated(1)
        if (c.keys.take(Key.UP, alt = true)) untranslated(-1)
        val state = when {
            read.problem != null || search.problem != null -> words.failedRead
            shown == null -> words.loading
            else -> null
        }
        if (state != null) {
            status(c, state, x, y, width, height)
            if (read.problem != null || search.problem != null) {
                if (c.button(words.retry, null, x + m.padX, y + height - m.px(25), Dress.PLAIN)) { read.begin(translator.texts.rows()); change() }
            }
            return
        }
        val narrow = m.across / m.unit < 560
        val rail = if (narrow) 0f else m.px(100)
        if (!narrow) mods(c, x, y, rail, height)
        val listWidth = round(if (narrow) width * 0.42f else (width - rail) / 2.12f)
        list(c, x + rail, y, listWidth, height, narrow)
        c.painter.fill(x + rail + listWidth, y, m.line, height, Color.LINE_SOFT)
        val editX = x + rail + listWidth + m.line
        val resting = shown!!.resting[editor.row?.key]
        if (shown!!.rows.isEmpty()) status(c, words.chooseText, editX, y, width - rail - listWidth - m.line, height)
        else if (resting != null) resting(c, resting, editX, y, width - rail - listWidth - m.line, height)
        else editor.paint(c, editX, y, width - rail - listWidth - m.line, height, false, { step(1) }, { step(-1) })
        if (editor.field?.focused == true && resting == null) searchFocused = false
    }

    private fun mods(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        val m = c.m
        val found = shown ?: return
        c.painter.fill(x, y, width, height, Color.DEEP)
        c.list(x, y + m.px(4), width, height - m.px(4), modsAt, found.mods.size + 1, m.px(25)) { i, top ->
            val row = if (i == 0) null else found.mods[i - 1]
            val name = row?.let { words.modName(supply, it.name) } ?: words.allTexts
            val active = row?.name == mod
            c.row(x, top, width, m.px(25), c.isOver(x, top, width, m.px(25)), Color.SURFACE_2, if (active) Color.CREAM else 0)
            c.text(c.painter.fit(name, width - m.px(24), m.body), x + m.px(6), top + middle(m.px(25), m.body.line), m.body, if (active) Color.TEXT else Color.MUTED)
            c.textFromRight(Words.number(row?.left ?: found.left), x + width - m.px(5), top + middle(m.px(25), m.meta.line), m.meta, Color.SUBTLE)
            if (c.isClicked(x, top, width, m.px(25))) { mod = row?.name; modOpen = false; change() }
        }
    }

    private fun list(c: Controls, x: Float, y: Float, width: Float, height: Float, narrow: Boolean) {
        val m = c.m
        val pad = m.px(6)
        var top = y + pad
        if (narrow) {
            val left = if (mod == null) shown!!.left else shown!!.mods.find { it.name == mod }?.left ?: 0
            val label = (mod?.let { words.modName(supply, it) } ?: words.allTexts) + " · " + words.remaining(left)
            c.painter.panel(x + pad, top, width - 2 * pad, m.smallButton, m.roundInside, Color.DEEP)
            c.painter.border(x + pad, top, width - 2 * pad, m.smallButton, m.roundInside, m.line, Color.LINE)
            c.text(c.painter.fit(label, width - 2 * pad - m.px(14), m.body), x + pad + m.px(4), top + middle(m.smallButton, m.body.line), m.body, Color.CREAM)
            c.painter.icon(Icon.RIGHT, x + width - pad - m.px(8), top + middle(m.smallButton, m.px(5)), m.px(5), Color.MUTED)
            if (c.isClicked(x + pad, top, width - 2 * pad, m.smallButton)) modOpen = !modOpen
            top += m.smallButton + m.px(4)
        }
        if (c.mouse.began && c.isOver(x + pad, top, width - 2 * pad, m.smallButton)) { searchFocused = true; editor.field?.focused = false }
        val next = c.search(query, words.findText, x + pad, top, width - 2 * pad, searchFocused)
        if (next != query) { query = next; change() }
        top += m.smallButton + m.px(4)
        var at = x + pad
        for ((kind, label) in listOf(Filter.ALL to words.allTexts, Filter.UNTRANSLATED to words.untranslated, Filter.MINE to words.mine)) {
            if (c.button(label, null, at, top, if (filter == kind) Dress.CHIP_ON else Dress.CHIP, 2f)) { filter = kind; change() }
            at += c.buttonWidth(label, null, 2f) + m.px(2)
        }
        top += m.smallButton + m.px(5)
        val bottom = y + height - m.px(16)
        listRoom = bottom - top
        rowHeight = m.px(31)
        c.painter.fill(x, top - m.line, width, m.line, Color.LINE_SOFT)
        if (modOpen) mods(c, x, top, width, listRoom)
        else {
            val rows = shown!!.rows
            if (rows.isEmpty()) status(c, if (filter == Filter.UNTRANSLATED && query.isEmpty()) words.doneTexts else words.noMatches, x, top, width, listRoom)
            c.list(x, top, width, listRoom, scroll, rows.size, rowHeight) { i, rowY ->
                val row = read.value?.get(rows[i].key) ?: rows[i]
                val chosen = editor.row?.key == row.key
                val resting = shown!!.resting[row.key]
                c.row(x, rowY, width, rowHeight, c.isOver(x, rowY, width, rowHeight), Color.CREAM_SOFT, if (chosen) Color.CREAM else 0)
                c.text(c.painter.fit((resting?.source ?: row.source).replace('\n', ' '), width - 2 * pad, m.meta), x + pad, rowY + m.px(4), m.meta, if (resting == null) Color.MUTED else Color.FAINT)
                val text = resting?.text ?: if (row.isTranslated || translator.edits[row.key] != null) row.shown else words.nothingYet
                val color = if (resting != null) Color.FAINT else if (row.isTranslated) Color.TEXT else Color.WARN
                c.text(c.painter.fit(text.replace('\n', ' '), width - 2 * pad, m.body), x + pad, rowY + m.px(6) + m.meta.line, m.body, color)
                c.painter.fill(x, rowY + rowHeight - m.line, width, m.line, Color.LINE_SOFT)
                if (c.isClicked(x, rowY, width, rowHeight)) select(i)
            }
        }
        c.painter.fill(x, bottom, width, m.line, Color.LINE_SOFT)
        c.text(if (search.isBusy) words.loading else words.lines(shown!!.rows.size), x + pad, bottom + middle(m.px(16), m.meta.line), m.meta, Color.SUBTLE)
    }

    private fun resting(c: Controls, edit: Edit, x: Float, y: Float, width: Float, height: Float) {
        if (restingKey != edit.key) {
            restingKey = edit.key
            restingSource = TextField(edit.source, words)
            restingText = TextField(edit.text, words)
        }
        val m = c.m
        val pad = m.px(7)
        c.text(words.staleSource, x + pad, y + pad, m.head, Color.MUTED, true)
        val top = y + pad + m.head.line + m.px(6)
        val room = round((height - (top - y) - m.px(34)) / 2)
        restingSource!!.paint(c, x + pad, top, width - 2 * pad, room, true)
        restingText!!.paint(c, x + pad, top + room + m.px(4), width - 2 * pad, room, true)
        if (c.button(words.forget, null, x + pad, y + height - m.px(24), Dress.PLAIN, height = m.button, isOn = !search.isBusy)) {
            translator.edits.drop(listOf(edit.key))
            change()
        }
    }

    private fun select(index: Int, focus: Boolean = true) {
        val found = shown?.rows ?: return
        if (index !in found.indices) return
        selected = index
        val rows = read.value ?: return
        editor.choose(rows[found[index].key] ?: found[index], rows)
        editor.field?.focused = focus
        if (focus) searchFocused = false
        scroll.show(index * rowHeight, rowHeight, listRoom)
    }

    private fun step(by: Int) {
        val rows = shown?.rows ?: return
        if (rows.isNotEmpty()) select(Math.floorMod(selected + by, rows.size))
    }

    private fun untranslated(by: Int) {
        val positions = shown?.untranslated ?: return
        if (positions.isEmpty()) return
        val found = positions.binarySearch(selected)
        val next = if (found >= 0) found + by else if (by > 0) -found - 1 else -found - 2
        select(positions[Math.floorMod(next, positions.size)])
    }
}
