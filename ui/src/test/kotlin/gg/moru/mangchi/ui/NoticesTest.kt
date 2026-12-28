package gg.moru.mangchi.ui

import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertTrue

class NoticesTest {
    private val canvas = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Canvas::class.java)) { _, method, _ ->
        when (method.name) {
            "place" -> Canvas.Place.WORLD
            "pixelsAcross" -> 1280
            "pixelsDown" -> 720
            "gameScale" -> 3f
            else -> null
        }
    } as Canvas

    private class Panel : NoticePanel(Typefaces.load(), Canvas.Place.WORLD, Color.SAGE) {
        val wasThere get() = time
        override fun width(m: Measures) = 100f
        override fun height(m: Measures) = 20f
        override fun content(c: Controls, x: Float, y: Float, width: Float, height: Float) {}
    }

    @Test
    fun `a notice is still there after the game stood still`() {
        val panel = Panel()
        panel.frame(canvas, 0f, 0f)
        Thread.sleep(400)
        panel.frame(canvas, 0f, 0f)
        assertTrue(panel.wasThere <= 100f, "${panel.wasThere} ms of it are gone, and nobody has seen it")
    }
}
