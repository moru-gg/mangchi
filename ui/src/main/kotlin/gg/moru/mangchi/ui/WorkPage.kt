package gg.moru.mangchi.ui

import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/** A result is taken only after it has arrived, on the next frame. */
internal class Later<T>(future: CompletableFuture<T>? = null) {
    private var future = future
    var value: T? = null
        private set
    var problem: Throwable? = null
        private set
    val isBusy get() = future != null

    fun begin(next: CompletableFuture<T>) {
        future = next
        problem = null
    }

    fun take(): Boolean {
        val ready = future ?: return false
        if (!ready.isDone) return false
        future = null
        try {
            value = ready.join()
        } catch (failed: CompletionException) {
            problem = (failed.cause ?: failed).takeUnless { it is java.util.concurrent.CancellationException }
        } catch (cancelled: java.util.concurrent.CancellationException) {
            problem = null
        }
        return true
    }
}

internal abstract class WorkPage(protected val words: Words, private val home: () -> Unit, private val wide: Boolean = false) : Page() {
    override val isLarge get() = true
    override val backLabel get() = words.settings
    override fun width(m: Measures) = if (wide) min(m.px(568), m.across - m.px(16)) else m.workAcross
    override fun height(m: Measures) = (if (wide) min(m.px(304), m.down - m.px(14)) else m.workDown) - m.bar - m.foot - 2 * m.line
    override fun back() = home()
}

internal fun status(c: Controls, text: String, x: Float, y: Float, width: Float, height: Float, color: Int = Color.MUTED) {
    val m = c.m
    val lines = c.painter.wrap(text, max(m.px(20), width - 2 * m.padX), m.body)
    var top = y + middle(height, lines.size * m.body.line)
    for (line in lines) {
        c.text(line, x + middle(width, c.painter.width(line, m.body)), top, m.body, color)
        top += m.body.line
    }
}

internal fun moruOff(c: Controls, words: Words, x: Float, y: Float, width: Float, height: Float, enable: () -> Unit) {
    val m = c.m
    val tall = m.head.line + m.px(4) + m.meta.line + m.px(8) + m.button
    val top = y + middle(height, tall)
    c.text(words.moruOff, x + middle(width, c.painter.width(words.moruOff, m.head, true)), top, m.head, Color.WARN, true)
    c.text(words.modsOnly, x + middle(width, c.painter.width(words.modsOnly, m.meta)), top + m.head.line + m.px(4), m.meta, Color.MUTED)
    val button = c.buttonWidth(words.enableMoru, null, 5f, m.body)
    if (c.button(words.enableMoru, null, x + middle(width, button), top + tall - m.button, Dress.SAGE, 5f, m.button, m.body)) c.last = enable
}

/** A value is committed once, when the pointer lets go. */
internal class Slider {
    private var held = false
    private var value = 0

    fun paint(c: Controls, x: Float, y: Float, width: Float, current: Int, range: IntRange, on: Boolean, change: (Int) -> Unit) {
        val m = c.m
        val height = m.px(12)
        if (on && c.mouse.began && c.isOver(x, y, width, height)) held = true
        if (held) {
            value = (range.first + (c.mouse.x - x) / width * (range.last - range.first)).toInt().coerceIn(range)
            if (!c.mouse.isDown) {
                held = false
                if (value != current) change(value)
            }
        } else value = current
        val top = y + middle(height, m.px(3))
        val way = (value - range.first).toFloat() / (range.last - range.first)
        val end = round(x + width * way)
        c.painter.faded(if (on) 1f else 0.4f) {
            c.painter.panel(x, top, width, m.px(3), m.px(1).toInt(), Color.SURFACE_3)
            c.painter.panel(x, top, end - x, m.px(3), m.px(1).toInt(), Color.SAGE)
            c.painter.panel(end - m.px(3), y + middle(height, m.px(6)), m.px(6), m.px(6), m.px(3).toInt(), Color.SAGE)
        }
    }
}
