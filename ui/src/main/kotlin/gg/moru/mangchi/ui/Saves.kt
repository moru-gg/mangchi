package gg.moru.mangchi.ui

import gg.moru.mangchi.core.EditChange
import gg.moru.mangchi.core.Translator
import gg.moru.mangchi.core.Saved
import gg.moru.mangchi.core.Supply
import gg.moru.mangchi.core.Switch
import java.nio.file.Files
import java.nio.file.Path
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CompletableFuture
import kotlin.math.round

internal class Saves(
    private val supply: Supply, private val translator: Translator, private val folder: Path, private val modpack: String?, words: Words,
    private val available: () -> Boolean, saveNow: Boolean = false, home: () -> Unit,
) : WorkPage(words, home) {
    private class Result(val saves: List<Saved>, val selected: Saved? = null, val load: Saved? = null, val message: String? = null)
    private val edits = translator.edits
    private val rows = Later(translator.texts.rows())
    private val read = Later<Result>()
    private val files = Later<List<Path>>()
    private val compare = Later<List<EditChange>>()
    private var saved: List<Saved> = emptyList()
    private var selected: Saved? = null
    private var importing = false
    private var message: String? = null
    private val at = Scroll()
    private val changesAt = Scroll()
    private val dates = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT)
    private val filesFolder = folder.resolve("mangchi/edits/files")

    init { if (saveNow) save() else refresh() }

    override val title get() = words.saves
    override val backLabel get() = words.textList
    override val isAvailable get() = available()
    override val hint get() = if (supply.isOn(Switch.MORU)) message ?: "" else null
    override val note get() = if (supply.isOn(Switch.MORU)) words.changedTexts(edits.all.size) else ""

    private fun refresh() { read.begin(CompletableFuture.supplyAsync { Result(edits.saves) }) }

    private fun choose(saved: Saved) {
        selected = saved
        changesAt.at = 0f
        compare.begin(CompletableFuture.supplyAsync { edits.compare(saved) })
    }

    fun save() {
        if (read.isBusy) return
        read.begin(CompletableFuture.supplyAsync {
            val saved = edits.save(modpack)
            Result(edits.saves, selected = saved, message = words.saved)
        })
    }

    private fun load() {
        val saved = selected ?: return
        if (read.isBusy || compare.isBusy || compare.value.isNullOrEmpty()) return
        read.begin(CompletableFuture.supplyAsync {
            edits.save(modpack)
            Result(edits.saves, load = saved, message = words.loaded)
        })
    }

    private fun forget() {
        val saved = selected ?: return
        if (read.isBusy) return
        read.begin(CompletableFuture.supplyAsync {
            edits.forget(saved)
            Result(edits.saves)
        })
        selected = null
    }

    private fun export() {
        if (read.isBusy) return
        read.begin(CompletableFuture.supplyAsync {
            Files.createDirectories(filesFolder)
            val stamp = SimpleDateFormat("yyyy-MM-dd HH-mm-ss-SSS", Locale.ROOT).format(Date())
            edits.write(filesFolder.resolve("$stamp.json"), modpack)
            Result(edits.saves, message = words.exported)
        })
    }

    private fun import() {
        importing = true
        at.at = 0f
        files.begin(CompletableFuture.supplyAsync {
            Files.createDirectories(filesFolder)
            Files.newDirectoryStream(filesFolder, "*.json").use { entries -> entries.toList().sortedBy { it.fileName.toString() } }
        })
    }

    private fun read(file: Path) {
        if (read.isBusy) return
        selected = null
        read.begin(CompletableFuture.supplyAsync { Result(edits.saves, selected = edits.read(file)) })
    }

    override fun leave(): Boolean {
        if (!importing) return false
        importing = false
        return true
    }

    override fun content(c: Controls, x: Float, y: Float, width: Float, height: Float) {
        if (!isAvailable) return
        if (!supply.isOn(Switch.MORU)) return moruOff(c, words, x, y, width, height) { supply.turn(Switch.MORU, true) }
        if (read.take()) {
            val result = read.value
            if (read.problem == null && result != null) {
                saved = result.saves
                result.load?.let { edits.load(it) }
                message = result.message
                (result.selected ?: selected?.takeIf { old -> saved.any { it.name == old.name && it.at == old.at } } ?: saved.firstOrNull())?.let(::choose)
                if (result.selected != null) importing = false
            }
        }
        files.take()
        compare.take()
        rows.take()
        val m = c.m
        if (c.keys.take(Key.S, control = true)) save()
        val pad = m.padX
        val left = round((width - 3 * pad) / 2.2f)
        val top = y + m.padY
        val bottom = y + height - m.px(43)
        c.text(if (importing) words.importFile else words.savedTimes, x + pad, top, m.body, Color.TEXT, true)
        val saveX = x + pad + left - c.buttonWidth(words.save, null, 3f)
        if (c.button(words.save, null, saveX, top, Dress.PLAIN, isOn = !read.isBusy)) save()
        val listTop = top + m.px(21)
        val count = if (importing) files.value.orEmpty().size else saved.size
        val state = when {
            read.isBusy || importing && files.isBusy -> words.loading
            read.problem != null || importing && files.problem != null -> words.failedFile
            count == 0 -> if (importing) words.noFiles else words.noSaves
            else -> null
        }
        if (state != null) {
            status(c, state, x + pad, listTop, left, bottom - listTop, if (read.problem != null || files.problem != null) Color.DANGER else Color.MUTED)
            if (read.problem != null || files.problem != null) {
                if (c.button(words.retry, null, x + pad, bottom - m.smallButton, Dress.PLAIN)) { if (importing) import() else refresh() }
            }
        } else c.list(x + pad, listTop, left, bottom - listTop, at, count, m.px(31)) { i, rowY ->
            val saved = if (importing) null else saved[i]
            val file = if (importing) files.value!![i] else null
            val chosen = saved != null && selected?.at == saved.at && selected?.name == saved.name
            c.row(x + pad, rowY, left, m.px(31), c.isOver(x + pad, rowY, left, m.px(31)), Color.SURFACE_2, if (chosen) Color.CREAM else 0)
            val label = saved?.let { dates.format(Date(it.at)) } ?: file!!.fileName.toString()
            c.text(c.painter.fit(label, left - m.px(10), m.body), x + pad + m.px(5), rowY + m.px(4), m.body, Color.TEXT)
            if (saved != null) c.text(c.painter.fit(listOf(saved.name, words.lines(saved.edits.size)).filter { it.isNotEmpty() }.joinToString(" · "), left - m.px(10), m.meta),
                x + pad + m.px(5), rowY + m.px(6) + m.body.line, m.meta, Color.MUTED)
            c.painter.fill(x + pad, rowY + m.px(31) - m.line, left, m.line, Color.LINE_SOFT)
            if (c.isClicked(x + pad, rowY, left, m.px(31))) { if (saved != null) choose(saved) else read(file!!) }
        }
        val rightX = x + 2 * pad + left
        val rightWidth = width - 3 * pad - left
        c.text(words.loadChanges, rightX, top, m.body, Color.TEXT, true)
        val changes = compare.value.orEmpty()
        val compareBottom = bottom - m.px(24)
        if (compare.isBusy || compare.problem != null || selected == null || changes.isEmpty()) {
            val text = if (compare.isBusy) words.loading else if (compare.problem != null) words.failedRead else if (selected == null) words.noSaves else words.noChange
            status(c, text, rightX, listTop, rightWidth, compareBottom - listTop)
        } else c.list(rightX, listTop, rightWidth, compareBottom - listTop, changesAt, changes.size, m.px(39)) { i, rowY ->
            val change = changes[i]
            val source = words.modName(supply, change.mod) + " · " + change.source.replace('\n', ' ')
            val base = rows.value?.get(change.key)?.translation ?: change.source
            c.text(c.painter.fit(source, rightWidth, m.meta), rightX, rowY + m.px(3), m.meta, Color.MUTED)
            val before = c.painter.fit(change.now ?: base, rightWidth, m.meta)
            val end = c.text(before, rightX, rowY + m.px(5) + m.meta.line, m.meta, Color.SUBTLE)
            c.painter.fill(rightX, round(rowY + m.px(5) + m.meta.line * 1.5f), end - rightX, m.line, Color.FAINT)
            c.text(c.painter.fit(change.then ?: base, rightWidth, m.body), rightX, rowY + m.px(7) + 2 * m.meta.line, m.body, Color.SAGE)
            c.painter.fill(rightX, rowY + m.px(39) - m.line, rightWidth, m.line, Color.LINE_SOFT)
        }
        if (c.button(words.load, null, rightX, compareBottom + m.px(4), Dress.SAGE, height = m.button, isOn = selected != null && !read.isBusy && !compare.isBusy && compare.problem == null && changes.isNotEmpty())) load()
        val delete = c.buttonWidth(words.forget, null, 3f)
        if (c.button(words.forget, null, rightX + rightWidth - delete, compareBottom + m.px(4), Dress.PLAIN, height = m.button, isOn = selected != null && selected in saved && !read.isBusy)) forget()
        var at = x + pad
        for ((label, action) in listOf(words.exportFile to ::export, words.importFile to ::import)) {
            if (c.button(label, null, at, bottom + m.px(5), Dress.PLAIN, isOn = !read.isBusy)) action()
            at += c.buttonWidth(label, null, 3f) + m.px(3)
        }
        val path = filesFolder.toAbsolutePath().toString()
        c.text(c.painter.fit(words.fileFolder + " · " + folder.relativize(filesFolder), width - 2 * pad, m.meta), x + pad, y + height - m.px(14), m.meta, Color.MUTED)
        if (c.isClicked(x + pad, y + height - m.px(14), width - 2 * pad, m.meta.line)) c.painter.canvas.clipboard(path)
    }
}
