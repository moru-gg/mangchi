package gg.moru.mangchi.core

import java.io.IOException
import java.util.EnumSet
import java.util.concurrent.CountDownLatch
import java.util.function.Supplier

/**
 * Has the translations for the installed mods, in the language the game is in, ready as a resource pack by the
 * time the game reads its packs.
 */
class Supply @JvmOverloads internal constructor(
    private val game: Game, address: String, private val patience: Long, checksAddress: String = About.CHECKS, rest: Long = Pictures.REST,
) {
    constructor(game: Game) : this(game, About.ADDRESS, PATIENCE)

    val log = game.log
    private val folder = Folder(game.folder.resolve(About.ID), log)
    private val state = State(folder)
    private val settings = Settings(folder)
    private val site = Site(address)
    private val isUp = CountDownLatch(1)

    @Volatile
    private var whenChanged: Runnable? = null

    @Volatile
    private var whenBooksChanged: Runnable? = null

    @Volatile
    private var whenTurned: Runnable? = null

    @Volatile
    private var whenEdited: Runnable? = null

    @Volatile
    private var whenUp: Runnable? = null

    @Volatile
    private var on: Set<Switch> = Switch.values().filterTo(EnumSet.noneOf(Switch::class.java), settings::isOn)

    /** The language a launcher wants, if that is another one than the last time. From then on it is the player's. */
    @Volatile
    private var wanted = Launcher(folder).language?.takeIf { it != state.text(State.WANTED) }

    /** Null while the game is in English. */
    @Volatile
    private var work: Work? = null

    /** The pack of this moment; null when there is none, or none yet. While ours are turned off, no translation is in it. */
    val pack: Pack? get() = work?.pack?.let { if (isOn(Switch.MORU)) it else it.bare }

    /** All that ours may have files for. The game asks only once, and there may be no pack yet when it does. */
    val namespaces: Set<String> get() = setOf(About.ID, Pack.OFF) + pack?.namespaces.orEmpty()

    /** What is in the game now; null while that is not known, or when there is nothing. */
    val overview: Overview? get() = work?.overview

    /** The language the game goes on in; null while nobody knows. */
    @Volatile
    var language: String? = null
        private set

    val checks = Checks(game, folder, checksAddress)
    val notices = Notices(state, System::nanoTime, { isOn(Switch.NOTICES) }, { isOn(Switch.MORU) }) { overview }
    val pictures = Pictures(game.folder, folder, site, log, isUp, rest) { work?.let { work -> work.pack?.let { work.language to it } } }

    /** What the whole game is written in; null where the game can't have another font. */
    val fonts: Fonts? = if (Able.hasFont(game)) Fonts(settings, log) { language } else null

    /** Of the game that runs. Set by who knows it. */
    @Volatile
    var texts: GameTexts? = null
        set(texts) {
            field = texts
            translate()
        }

    /** Whether texts can be changed by hand here, once somebody has turned that on. */
    val canEdit: Boolean get() = texts != null && work != null && Able.hasEdits(game)

    @Volatile
    private var translating: Translator? = null

    /** What the player changes by hand; null while that is off, where the game can't show it, and until all that he has changed is read. */
    val translator: Translator?
        get() = translating?.takeIf { it.edits.language == work?.language && canEdit && isOn(Switch.TRANSLATOR) && isOn(Switch.MORU) }

    /** The key for the screens: `F6`, nothing for none, and null at the first start with a modpack. */
    var key: String? by settings::key

    /** The one for changing texts, in the same way. There is none as long as nobody wants to. */
    var editKey: String? by settings::editKey

    /** Whether somebody wants to change texts by hand, in a version of the game that lets him. */
    fun isEditing() = isOn(Switch.TRANSLATOR) && Able.hasEdits(game)

    @Volatile
    var names: NameStyle = settings.names
        set(style) {
            field = style
            settings.names = style
            whenTurned?.run()
        }

    /** The pictures that somebody wants in his language. */
    val pictureKinds: Set<PictureKind>
        get() = if (isOn(Switch.PICTURES) && isOn(Switch.MORU)) PictureKind.values().filterTo(HashSet()) { isOn(it.switch) } else emptySet()

    /** The hashes of names that the player has given himself, and that are none of the modpack's therefore. */
    val named: Set<String> get() = state.texts(State.NAMED)

    fun keepNamed(hashes: Collection<String>) = state.save(State.NAMED to hashes.sorted())

    /** One more key between Korean and English, by GLFW's number; 0 for none. */
    var typingKey: Int
        get() = settings.typingKey
        set(key) {
            settings.typingKey = key
            whenTurned?.run()
        }

    /** Null as long as nobody has said anything. */
    @Volatile
    private var typing = settings.said(Switch.TYPING)
    private val isComputerKorean = Options.ofComputer() == KOREAN

    fun isOn(switch: Switch) = if (switch == Switch.TYPING) typing ?: (isComputerKorean || language == KOREAN) else switch in on

    /** For what can be turned off in the file alone; on unless it is named there. */
    fun isOn(id: String) = settings.isOn(id)

    fun turn(switch: Switch, isOn: Boolean) {
        if (switch == Switch.TYPING) {
            typing = isOn
            settings.say(switch, isOn)
        } else {
            on = if (isOn) on + switch else on - switch
            settings.turn(switch, isOn)
        }
        translate()
        if (switch == Switch.MORU) {
            if (isOn) notices.turnedOn()
            whenChanged?.run()
            if (work?.pack?.let { it.pagesUnlike(it.bare) }.orEmpty().isNotEmpty()) whenBooksChanged?.run()
        }
        whenTurned?.run()
        if (switch == Switch.UPDATES && isOn) work?.takeNewsLater()
    }

    /** Reads what the player has changed in this language, beside the game, for the first time that somebody wants to see it. */
    private fun translate() {
        val language = work?.language ?: return
        val texts = texts ?: return
        if (!canEdit || !isOn(Switch.TRANSLATOR) || !isOn(Switch.MORU) || translating?.edits?.language == language) return
        val read = Runnable {
            synchronized(texts) {
                if (translating?.edits?.language == language) return@Runnable
                val edits = Edits(folder, language, log)
                edits.whenChanged { whenEdited?.run() }
                translating = Translator(edits, texts)
            }
            whenEdited?.run()
        }
        Thread(read, "${About.ID} edits").apply { isDaemon = true }.start()
    }

    /**
     * All texts of the game, for [GameTexts], which knows what is in it.
     *
     * @param english all that the game has in English, by the keys
     * @param packs whose file each of these is in; those of the loader are in none
     * @param shown what the player's language says without what he has changed by hand
     * @param seen the texts of the modpack that were drawn of late, in English
     */
    fun rows(english: Map<*, *>, packs: Packs, shown: Map<*, *>, seen: Supplier<Set<String>>): TextRows =
        AllTexts(game, language ?: ENGLISH).rows(english, packs, shown, translator?.edits?.all.orEmpty(), pack?.english.orEmpty(), seen)

    /** Whether the site has something newer that the player has to take himself, and would see then. */
    fun hasNews() = isOn(Switch.MORU) && work?.news != null

    /** To choose other translations with; null while the game is in English. */
    fun choosing(): Choosing? = work?.let { Choosing(it, log) }

    /** Begins with the language the game will most likely be in, well before the game itself knows. */
    fun start() {
        val set = try {
            Options.language(game.folder)
        } catch (unreadable: IOException) {
            null
        }
        if (wanted != null) state.save(State.WANTED to wanted)
        use(languageFor(set))
    }

    /**
     * @param set the language in the game's options as they were read
     * @return the one to go on with
     */
    fun settle(set: String): String {
        val language = languageFor(set) ?: set
        if (language != set) log.info("the game goes on in $language")
        keep(language)
        return language
    }

    /** Somebody has chosen a language in the game. */
    fun remember(language: String) {
        wanted = null
        keep(language)
    }

    private fun keep(language: String) {
        if (state.text(State.LANGUAGE) != language) state.save(State.LANGUAGE to language)
        use(language)
    }

    /**
     * English is what the game has when nobody has said anything, so the first time the computer's language
     * goes over it. After that English is somebody's choice if it was chosen in the game; if only the file
     * says so, a launcher has put a modpack's own back, and the language is what it was.
     */
    private fun languageFor(set: String?): String? =
        wanted ?: if (set == null || set == ENGLISH) state.text(State.LANGUAGE) ?: Options.ofComputer() ?: set else set

    private fun use(language: String?) {
        this.language = language
        val last = work
        if (last?.language == language) return
        last?.stop()
        val next = if (language == null || language == ENGLISH || !CODE.matches(language)) null
        else Work(game, language, folder, state, settings, site, last, patience, isUp, ::changed)
        work = next
        pictures.look()
        next?.start()
        pictures.lookLater()
        translate()
    }

    private fun changed(by: Work, areBooks: Boolean) {
        if (work !== by) return
        whenChanged?.run()
        if (areBooks) whenBooksChanged?.run()
        pictures.look()
    }

    /** While the first pack is on its way this waits, but not longer than a person would. */
    fun await() {
        work?.await()
    }

    /** The game has read all it reads at its start. What can wait has waited for this. */
    fun gameIsUp() {
        if (isUp.count == 0L) return
        isUp.countDown()
        val begin = Runnable {
            whenUp?.run()
            notices.begin()
            checks.deliver()
        }
        Thread(begin, "${About.ID} start").apply { isDaemon = true }.start()
    }

    /** Runs once, beside the game, when that has started. */
    fun whenUp(action: Runnable) {
        whenUp = action
    }

    /** Runs whenever the game should read its languages again. */
    fun whenChanged(action: Runnable) {
        whenChanged = action
    }

    /** Runs whenever there are other pages in guide books. */
    fun whenBooksChanged(action: Runnable) {
        whenBooksChanged = action
    }

    /** Runs whenever something is turned on or off. */
    fun whenTurned(action: Runnable) {
        whenTurned = action
    }

    /** Runs whenever the player has changed a text himself, and once those of a language are here. */
    fun whenEdited(action: Runnable) {
        whenEdited = action
    }

    internal companion object {
        private const val ENGLISH = "en_us"
        private const val KOREAN = "ko_kr"

        /** Goes into an address and into names of files. */
        val CODE = Regex("[a-zA-Z0-9_]{2,32}")

        /** What a start may take longer for, from its beginning. */
        private const val PATIENCE = 10_000L
    }
}
