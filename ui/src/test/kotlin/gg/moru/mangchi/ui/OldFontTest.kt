package gg.moru.mangchi.ui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type

/** Our own classes for 1.12.2, as F8 changes the fonts of a screen with them. */
class OldFontTest {
    private val game = OldGame()
    private val minecraft = game.loadClass("net.minecraft.client.Minecraft").getConstructor().newInstance()
    private val place = minecraft.javaClass.getField("fontRenderer")
    private val fonts = game.loadClass("gg.moru.mangchi.ui.game.Below").getDeclaredField("FONTS").apply { isAccessible = true }.get(null) as Swap

    private fun font() = place.type.constructors.single().newInstance(null, null, null, false)

    /** As with a screen, which has the font in a field and so among its parts. */
    private fun begin(): Any {
        fonts.`in`(minecraft)
        fonts.inParts(minecraft, Any::class.java)
        return place.get(minecraft)
    }

    /** All that somebody may ask of a font. What draws with itself never comes back from there. */
    private fun ask(font: Any) {
        for (method in place.type.declaredMethods) {
            val values = method.parameterTypes.map<Class<*>, Any> { type ->
                when (type) {
                    Int::class.java -> 1
                    Float::class.java -> 1f
                    Boolean::class.java -> true
                    Char::class.java -> 'a'
                    else -> "text"
                }
            }
            method.invoke(font, *values.toTypedArray())
        }
    }

    @Test
    fun `a font of ours comes to an end, in whichever order fonts are put there`() {
        val own = font()
        place.set(minecraft, own)
        val taken = begin()
        assertEquals("GameFont", taken.javaClass.simpleName)
        ask(taken)
        fonts.back()
        assertSame(own, place.get(minecraft))
        ask(taken)
        assertSame(taken, begin())
        ask(taken)

        // A mod has another one while the screen is drawn, and later puts back what it took then.
        val ofMod = font()
        place.set(minecraft, ofMod)
        fonts.back()
        assertSame(ofMod, place.get(minecraft))
        val another = begin()
        assertNotSame(taken, another)
        ask(another)
        fonts.back()
        place.set(minecraft, taken)
        ask(begin())
        fonts.back()
        assertSame(taken, place.get(minecraft))
        ask(taken)
    }
}

/** Our screen for 1.12.2, which hears of a key and of its letter at once. */
class OldScreenTest {
    /** What is typed into a page that has a use for every key, as for the S of Ctrl+S. */
    private fun typed(letters: String, vararg held: String): String {
        val typed = StringBuilder()
        val page = object : Overlay {
            override fun frame(canvas: Canvas, mouseX: Float, mouseY: Float) = Unit
            override fun pressed(x: Float, y: Float, button: Int) = Unit
            override fun released(x: Float, y: Float, button: Int) = Unit
            override fun key(key: Int, control: Boolean, shift: Boolean, alt: Boolean) = true
            override fun typed(codePoint: Int) { typed.appendCodePoint(codePoint) }
            override fun closed() = Unit
        }
        val type = OldGame("isAllowedCharacter", *held).loadClass("gg.moru.mangchi.ui.game.GameScreen")
        val screen = type.getConstructor(Overlay::class.java).newInstance(page)
        val keyTyped = type.getDeclaredMethod("keyTyped", Char::class.java, Int::class.java).apply { isAccessible = true }
        letters.forEach { keyTyped.invoke(screen, it, 31) }
        return typed.toString()
    }

    @Test
    fun `a letter is typed whatever its key is there for`() {
        assertEquals("Serif 산책", typed("Serif 산책"))
        assertEquals("", typed("s", "isCtrlKeyDown"))
        assertEquals("ś", typed("ś", "isCtrlKeyDown", "isAltKeyDown"))
    }
}

/** What we have of the game to compile against. There is nothing in its methods, so here they say nothing, and those in [yes] say yes. */
private class OldGame(private vararg val yes: String) : ClassLoader(OldGame::class.java.classLoader) {
    private val folders = System.getProperty("game1.12.2").split(File.pathSeparator)

    override fun findClass(name: String): Class<*> {
        val file = folders.map { File(it, name.replace('.', '/') + ".class") }.firstOrNull { it.isFile } ?: throw ClassNotFoundException(name)
        val writer = ClassWriter(0)
        ClassReader(file.readBytes()).accept(object : ClassVisitor(Opcodes.ASM9, writer) {
            override fun visitMethod(access: Int, name: String, descriptor: String, signature: String?, exceptions: Array<String>?) =
                super.visitMethod(access and Opcodes.ACC_NATIVE.inv(), name, descriptor, signature, exceptions).also {
                    if (access and Opcodes.ACC_NATIVE != 0) {
                        val type = Type.getReturnType(descriptor)
                        it.visitCode()
                        when (type.sort) {
                            Type.VOID -> Unit
                            Type.LONG -> it.visitInsn(Opcodes.LCONST_0)
                            Type.FLOAT -> it.visitInsn(Opcodes.FCONST_0)
                            Type.DOUBLE -> it.visitInsn(Opcodes.DCONST_0)
                            Type.OBJECT, Type.ARRAY -> it.visitInsn(Opcodes.ACONST_NULL)
                            else -> it.visitInsn(if (name in yes) Opcodes.ICONST_1 else Opcodes.ICONST_0)
                        }
                        it.visitInsn(type.getOpcode(Opcodes.IRETURN))
                        it.visitMaxs(2, Type.getArgumentsAndReturnSizes(descriptor) shr 2)
                        it.visitEnd()
                    }
                }
        }, 0)
        val type = writer.toByteArray()
        return defineClass(name, type, 0, type.size)
    }
}
