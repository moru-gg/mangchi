package gg.moru.mangchi.ui

import gg.moru.mangchi.core.Choosing
import gg.moru.mangchi.core.Game
import gg.moru.mangchi.core.Notices.Notice
import gg.moru.mangchi.core.Supply
import gg.moru.mangchi.core.Switch
import gg.moru.mangchi.core.Translator

/** The pages, and the ways between them. */
internal class Pages private constructor(
    private val supply: Supply, private val game: Game, private val choosing: Choosing?, private val key: KeyChoice?, private val typingKey: KeyChoice,
    private val words: Words, private val editKey: KeyChoice?,
) {
    private val shown = Shown(supply, game.folder, choosing, words).apply { look() }
    private lateinit var stage: Stage

    private fun home(): Page = Home(shown, ::choose, { works -> say(works, null) }, ::settings)

    private fun settings() = stage.go(Preferences(supply, words, key, typingKey, editKey, ::font, ::texts, { saves(false) }, ::goHome))

    private fun font() { supply.fonts?.let { stage.go(FontPage(it, words, ::settings)) } }

    private fun available() = supply.canEdit && supply.isOn(Switch.TRANSLATOR)

    private fun textPage(): Page? {
        if (!available()) return null
        return ready(words.textList, wide = true) { TextList(supply, it, words, ::available, { saves(true) }, { saves(false) }, ::settings) }
    }

    private fun texts() { textPage()?.let(stage::go) }

    private fun saves(saveNow: Boolean) {
        if (!available()) return
        stage.go(ready(words.saves) { Saves(supply, it, game.folder, shown.modpack.name, words, ::available, saveNow, ::texts) })
    }

    private fun ready(name: String, wide: Boolean = false, make: (Translator) -> Page): Page {
        if (supply.isOn(Switch.MORU)) supply.translator?.let { return make(it) }
        return object : WorkPage(words, ::settings, wide) {
            override val title get() = name
            override val isAvailable get() = available()
            override fun content(c: Controls, x: Float, y: Float, width: Float, height: Float) {
                if (!supply.isOn(Switch.MORU)) {
                    moruOff(c, words, x, y, width, height) { supply.turn(Switch.MORU, true) }
                    return
                }
                val translator = supply.translator
                if (translator == null) status(c, words.loading, x, y, width, height)
                else if (!c.areFrozen) c.last = { stage.go(make(translator)) }
            }
        }
    }

    private fun goHome() = stage.go(home())

    private fun choose() {
        if (choosing != null) stage.go(Choose(shown, choosing, ::goHome, ::say))
    }

    /** @param of the mod somebody looks at; null for none */
    private fun say(works: Boolean, of: Thing?) {
        if (!supply.isOn(Switch.MORU)) return goHome()
        val subjects = shown.subjects(of)
        // Without a modpack's translation there is one for each mod, and somebody has to say which.
        if (subjects.isEmpty()) choose() else stage.go(saying(subjects, works))
    }

    private fun saying(subjects: List<Subject>, works: Boolean) = Say(subjects, works, words, supply.checks, game, ::goHome) { said ->
        if (said.thing.mod == null) supply.notices.end(Notice.GOOD)
    }

    companion object {
        /** All texts, to be changed one after the other; null while that is off. */
        fun texts(faces: Typefaces, supply: Supply, game: Game, hotkey: Hotkey?, editKey: Hotkey?, whenClosed: Runnable): Stage? {
            if (!supply.canEdit || !supply.isOn(Switch.TRANSLATOR)) return null
            val words = Words.of(supply.language)
            val key = hotkey?.let(::KeyChoice)
            val typingKey = KeyChoice(TypingKey(supply, words))
            val edit = editKey?.let(::KeyChoice)
            val pages = Pages(supply, game, null, key, typingKey, words, edit)
            val first = pages.textPage() ?: return null
            pages.stage = Stage(faces, words, key, typingKey, first, edit) { whenClosed.run() }
            return pages.stage
        }

        /**
         * @param hotkey what opens and closes it, if anything does
         * @param editKey what begins and ends the changing of texts, if anything does
         * @param works to begin with saying that the translation does, or does not; null for the first page
         */
        fun open(faces: Typefaces, supply: Supply, game: Game, hotkey: Hotkey?, editKey: Hotkey?, works: Boolean?, whenClosed: Runnable): Stage {
            val choosing = supply.choosing()
            val words = Words.of(supply.language)
            val key = hotkey?.let(::KeyChoice)
            val typingKey = KeyChoice(TypingKey(supply, words))
            val edit = editKey?.let(::KeyChoice)
            val pages = Pages(supply, game, choosing, key, typingKey, words, edit)
            val subjects = if (works == null) emptyList() else pages.shown.subjects(null)
            val first = if (!supply.isOn(Switch.MORU) || works == null || subjects.isEmpty()) pages.home() else pages.saying(subjects, works)
            pages.stage = Stage(faces, words, key, typingKey, first, edit) {
                choosing?.close()
                whenClosed.run()
            }
            return pages.stage
        }
    }
}
