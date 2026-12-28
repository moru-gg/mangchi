package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Log
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class GuardTest {
    private val said = ArrayList<String>()
    private val log = object : Log {
        override fun info(message: String) {}
        override fun warn(message: String, cause: Throwable) {
            said += "$cause"
        }
    }
    private var isGone = false
    private val canvas = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Canvas::class.java)) { _, method, _ ->
        if (method.name == "close") isGone = true
        null
    } as Canvas

    /** A page that a mod or another version of the game does not agree with. */
    private class Broken : Overlay {
        var isClosed = false
        override fun frame(canvas: Canvas, mouseX: Float, mouseY: Float) {
            throw NoSuchMethodError("renderBackground")
        }
        override fun pressed(x: Float, y: Float, button: Int) {
            error("pressed")
        }
        override fun released(x: Float, y: Float, button: Int) {}
        override fun key(key: Int, control: Boolean, shift: Boolean, alt: Boolean): Boolean = error("key")
        override fun closed() {
            isClosed = true
        }
    }

    @Test
    fun `a page that does not work goes away, and the game goes on`() {
        val page = Broken()
        val guard = Guard(page, log)
        guard.pressed(1f, 1f, 0)
        assertFalse(guard.key(Key.ENTER.code, false, false, false))
        guard.frame(canvas, 1f, 1f)
        assertEquals(true, isGone)
        guard.closed()
        assertEquals(true, page.isClosed, "or it would never open again")
        assertEquals(1, said.size, "once is enough: $said")
    }
}
