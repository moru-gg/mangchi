package gg.moru.mangchi.ui

import java.io.File
import java.net.URL
import java.net.URLClassLoader
import kotlin.test.Test
import kotlin.test.assertSame

/** 게임 클래스 사이에 정의되는 화면 클래스. F8의 화면은 F6의 화면을 상속함 */
class GameSideTest {
    /** 한 버전의 게임. 컴파일용 빈 클래스 사용 */
    private class Game(version: String) :
        URLClassLoader(System.getProperty("game$version").split(File.pathSeparator).map { File(it).toURI().toURL() }.toTypedArray(), GameSide::class.java.classLoader)

    /** 게임을 새로 실행할 때처럼 아무것도 정의하지 않은 [GameSide] */
    private class Start : URLClassLoader(arrayOf<URL>(GameSide::class.java.protectionDomain.codeSource.location), GameSide::class.java.classLoader) {
        private val define = loadClass(GameSide::class.java.name)
            .getDeclaredMethod("define", String::class.java, String::class.java, Int::class.java, ClassLoader::class.java).apply { isAccessible = true }

        override fun loadClass(name: String, resolve: Boolean): Class<*> =
            if (name.startsWith(GameSide::class.java.name)) findLoadedClass(name) ?: findClass(name) else super.loadClass(name, resolve)

        fun define(type: String, version: String, game: ClassLoader) = define.invoke(null, type, version, 0, game) as Class<*>
    }

    @Test
    fun `both screens are there, whichever key was the first`() {
        for (version in GameSide.versions()) {
            for (order in listOf(listOf("GameOver", "GameScreen"), listOf("GameScreen", "GameOver"))) {
                val game = Game(version)
                val start = Start()
                val screens = order.associateWith { start.define(it, version, game) }
                assertSame(screens["GameScreen"], screens["GameOver"]!!.superclass, "$version, $order")
                assertSame(screens["GameScreen"], start.define("GameScreen", version, game), "$version, $order")
            }
        }
    }
}
