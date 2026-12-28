package gg.moru.mangchi.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PictureKindTest {
    private fun mod(id: String, name: String) = Mod(id, name, "mods/$id.jar", null, listOf(id))

    private val mods = listOf(
        mod("occultism", "Occultism"), mod("create_enchantment_industry", "Create: Enchantment Industry"), mod("trains", "Create Steam 'n' Rails"),
        mod("modularrouters", "Modular Routers"), mod("sophisticatedstorage", "Sophisticated Storage"), mod("the_bumblezone", "The Bumblezone"),
    )
    private val kinds = PictureKinds(mods, { "Prominence II: Hasturian Era" }, setOf("atm:textures/pics/the_start.png"))

    /** @param was the words that were in it, with an x for each letter, as recipes have them */
    private fun recipe(was: String, role: String = "title", kind: String? = null) = Recipe.all(
        Json.read(
            """{"a.png":[{${kind?.let { "\"kind\":\"$it\"," }.orEmpty()}"of":"${"a".repeat(64)}","pieces":[""" +
                """{"box":[1,2,3,4],"was":"$was","role":"$role","text":"글"},{"box":[5,6,7,8],"was":"xx"}]}]}""",
        ),
    ).getValue("a.png")

    private fun assertKind(kind: PictureKind, vararg names: String, was: String = "xxxx", role: String = "button") {
        for (name in names) assertEquals(kind, kinds.of(name, recipe(was, role)), name)
    }

    @Test
    fun `what the translation says goes first`() {
        assertEquals(PictureKind.MENU, kinds.of("create:textures/gui/logo.png", recipe("xxxxxx", kind = "menu")))
        assertEquals(PictureKind.LOGO, kinds.of("create:textures/gui/logo.png", recipe("xxxxxx", kind = "poster")))
    }

    @Test
    fun `a logo is called one, or lies where the title of the game is`() {
        assertKind(
            PictureKind.LOGO, "create:textures/gui/logo.png", "config/fancymenu/assets/pack_logo_2.png", "a:textures/gui/wordmark.png",
            "minecraft:textures/gui/title/edition.png", "aether:textures/gui/title/aether.png", "config/fancymenu/assets/title.png",
            "config/fancymenu/assets/main_title_big.png",
        )
        assertKind(PictureKind.MENU, "a:textures/gui/logout.png", "a:textures/gui/logon.png", "a:textures/gui/logoff.png", "a:textures/gui/title/back/ground.png")
    }

    @Test
    fun `a picture with the name of a mod or of the modpack is a logo`() {
        assertKind(PictureKind.LOGO, "occultism:textures/gui/occultism_title.png", was = "xxxxxxxxx")
        assertKind(PictureKind.LOGO, "modularrouters:textures/gui/routers.png", was = "xxxxxxx xxxxxxx")
        assertKind(PictureKind.LOGO, "bumblezone:textures/gui/bumblezone.png", was = "xxxxxxxxxx")
        assertKind(PictureKind.LOGO, "a:textures/gui/trains/title.png", role = "title")
        assertKind(PictureKind.LOGO, "config/fancymenu/assets/prominence.png", role = "name")
        // The words are others.
        assertKind(PictureKind.MENU, "occultism:textures/gui/occultism_title.png", was = "xxxxx xx xxxx")
        assertKind(PictureKind.MENU, "a:textures/gui/welcome.png", was = "xxxxxxx", role = "title")
    }

    @Test
    fun `what a quest or a book shows is for a guide, whatever it says`() {
        assertKind(
            PictureKind.GUIDE, "atm:textures/pics/the_start.png", "prominent:textures/quests/storage.png", "prominent:textures/questpics/storage.png",
            "botania:textures/gui/entries/trinkets.png", "ae2:ae2guide/pic.png", "a:textures/book/occultism.png", "a:patchouli_books/b/occultism.png",
            was = "xxxxxxxxx", role = "title",
        )
        assertKind(PictureKind.MENU, "a:textures/gui/conquest/start.png", "a:textures/gui/bookshelf/start.png")
    }

    @Test
    fun `the kind goes along, and draws nothing else`() {
        val plain = recipe("xxxx")
        val menu = plain.map { it.of(PictureKind.MENU) }
        assertEquals(plain.single().json, menu.single().json)
        assertNull(plain.single().kind)
        val read = Recipe.all(Json.read(Recipe.write(mapOf("a.png" to menu)))).getValue("a.png").single()
        assertEquals(PictureKind.MENU, read.kind)
        assertEquals(plain.single().json, read.json)
        assertEquals(plain, Recipe.all(Json.read(Recipe.write(mapOf("a.png" to plain)))).getValue("a.png"))
    }
}
