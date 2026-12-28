package gg.moru.mangchi.core

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InstanceTest {
    private val launcher: Path = Files.createTempDirectory("launcher")
    private val game: Path = Files.createDirectories(launcher.resolve("instances/pack/minecraft"))

    @AfterTest
    fun clean() {
        launcher.toFile().deleteRecursively()
    }

    private fun file(path: String, text: String = "picture"): Path =
        game.resolve(path).normalize().also { Files.createDirectories(it.parent) }.also { Files.write(it, text.toByteArray()) }

    @Test
    fun `CurseForge's name and picture, not those of a mod in it`() {
        val picture = file("profile/own.png")
        file(
            "minecraftinstance.json",
            """{"baseModLoader":{"name":"forge-47.4.0"},"installedAddons":[{"name":"Create, \"6\"","profileImagePath":"x"}],
               "profileImagePath":${text(picture)},"tags":["name"],"name":"내 크래프트 \u0032","isUnlocked":false}""",
        )
        assertEquals("내 크래프트 2", Instance(game).name)
        assertEquals(picture, Instance(game).picture)
    }

    private fun text(path: Path) = StringBuilder().also { Json.write(path.toString(), it) }

    @Test
    fun `Prism's, which lie beside the game folder`() {
        file("../instance.cfg", "[General]\nInstanceType=OneSix\niconKey=cte2\nname=Craft to Exile 2\n")
        val picture = file("../../../icons/cte2.png")
        assertEquals("Craft to Exile 2", Instance(game).name)
        assertEquals(picture, Instance(game).picture!!.normalize())
    }

    @Test
    fun `the picture that a modpack has for the window`() {
        file("config/fancymenu/options.txt", "##[window]\n\nB:show_custom_window_icon = 'true';\nS:custom_window_icon_32 = '/config/fancymenu/assets/icon.png';\n")
        assertNull(Instance(game).picture)
        assertEquals(file("config/fancymenu/assets/icon.png"), Instance(game).picture)
    }

    @Test
    fun `nothing in a game without a launcher, or with files that make no sense`() {
        assertNull(Instance(game).name)
        file("minecraftinstance.json", """{"name":["a"],"profileImagePath":"\u0000","broken""")
        assertNull(Instance(game).name)
        assertNull(Instance(game).picture)
    }
}
