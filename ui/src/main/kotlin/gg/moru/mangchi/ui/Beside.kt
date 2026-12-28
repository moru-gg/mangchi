package gg.moru.mangchi.ui

import java.util.function.Supplier
import kotlin.math.max
import kotlin.math.round

/**
 * The syllable that somebody is in the middle of, for a field that cannot show it: below the field, or in the lower left
 * where nobody knows its place, until it is done.
 */
internal class Beside(
    private val screens: Screens, private val text: Supplier<String>, private val place: Supplier<IntArray?>,
) : Glance, Overlay {
    private var painter: Painter? = null
    private var view: View? = null
    private var shown = ""
    private var last = 0L

    override fun draw(graphics: Any) {
        shown = text.get()
        if (shown.isNotEmpty()) {
            last = System.nanoTime()
            val faces = screens.typefaces() ?: return
            val view = view ?: screens.view(this).also {
                painter = Painter(faces)
                view = it
            }
            view.draw(graphics)
        } else if (view != null && System.nanoTime() - last > KEPT) {
            view?.end()
            view = null
        }
    }

    override fun frame(canvas: Canvas, mouseX: Float, mouseY: Float) {
        val painter = painter ?: return
        val m = Measures(canvas.pixelsAcross(), canvas.pixelsDown(), max(1, round(canvas.gameScale()).toInt()))
        painter.begin(canvas)
        val across = painter.width(shown, m.body)
        val width = across + m.px(7)
        val height = m.body.line + m.px(5)
        var x = m.px(4)
        var y = m.down - height - m.px(4)
        place.get()?.let { (left, top, bottom) ->
            val scale = canvas.gameScale()
            val below = bottom * scale + m.px(2)
            x = (left * scale).coerceIn(0f, m.across - width)
            y = if (below + height <= m.down) below else (top * scale - height - m.px(2)).coerceAtLeast(0f)
        }
        val round = m.roundInside
        painter.shadow(x, y + m.px(1), width, height, round, m.px(4).toInt(), 0x80_00_00_00.toInt())
        painter.panel(x, y, width, height, round, Color.PANEL)
        painter.border(x, y, width, height, round, m.line, Color.LINE_STRONG)
        val left = x + m.px(3.5f)
        painter.text(shown, left, y + m.px(2), m.body, Color.TEXT)
        painter.fill(left, y + m.px(2) + m.body.line, across, m.line, Color.CREAM)
        painter.end()
    }

    override fun press() = false

    override fun pressed(x: Float, y: Float, button: Int) {}

    override fun released(x: Float, y: Float, button: Int) {}

    override fun closed() {}

    private companion object {
        /** Whoever writes a syllable writes another one soon. */
        const val KEPT = 10_000_000_000L
    }
}
