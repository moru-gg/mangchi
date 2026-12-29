package gg.moru.mangchi.core

/**
 * Translations that somebody wants instead of those the site has put together, by their ids.
 *
 * @property mods by namespace
 */
internal class Chosen(val modpack: String?, val mods: Map<String, String>) {
    val isNothing get() = modpack == null && mods.isEmpty()

    override fun equals(other: Any?) = other is Chosen && other.modpack == modpack && other.mods == mods
    override fun hashCode() = 31 * modpack.hashCode() + mods.hashCode()
    override fun toString() = "$modpack ${mods.toSortedMap()}"
}

/** What a player can turn on and off. */
enum class Switch(internal val id: String, internal val isUsual: Boolean = true) {
    /** Everything of ours. Without it there are only the texts that mods bring in the player's language. */
    MORU("moru"),

    /** New translations come by themselves. */
    UPDATES("updates"),

    /** Texts that are written in the code of mods. */
    CODE("code"),
    QUESTS("quests"),

    /** Pictures with writing on them. For all of these there is one more, [PictureKind.switch]. */
    PICTURES("pictures"),
    GUIDE_PICTURES("guide-pictures"),
    MENU_PICTURES("menu-pictures"),

    /** A name is what its makers have made of it, so these are for those who ask. */
    LOGOS("logos", isUsual = false),

    /** Things are found by their English names too, and by the first letters of the Korean ones. */
    SEARCH("search"),

    /** Korean is put together by us as it is typed. As long as nobody has said anything it goes by the language. */
    TYPING("typing"),
    NOTICES("notices"),

    /** Texts can be changed by hand where they are seen. */
    TRANSLATOR("translator", isUsual = false),
}

/**
 * What the player has set. A launcher or whoever makes a modpack may write the file too, so it is read anew
 * each time, and what we do not know in it stays.
 */
internal class Settings(private val folder: Folder) {
    private fun read() = folder.json(NAME)

    fun chosen(language: String): Chosen {
        val chosen = (read()[CHOSEN] as? Map<*, *>)?.get(language) as? Map<*, *>
        val mods = (chosen?.get(MODS) as? Map<*, *>).orEmpty()
        return Chosen(
            chosen?.get(MODPACK) as? String,
            mods.entries.mapNotNull { (name, id) -> if (name is String && id is String) name to id else null }.toMap(),
        )
    }

    fun choose(language: String, chosen: Chosen) = change { root ->
        val languages = LinkedHashMap<Any?, Any?>(root[CHOSEN] as? Map<*, *> ?: emptyMap<Any, Any>())
        if (chosen.isNothing) languages -= language else languages[language] = mapOf(MODPACK to chosen.modpack, MODS to chosen.mods)
        root[CHOSEN] = languages
    }

    /** `F6`, or nothing when there is no key; null as long as nobody has looked which one is free. */
    var key: String?
        get() = read()[KEY] as? String
        set(name) = change { it[KEY] = name }

    /** The same for the one that begins the changing of texts. */
    var editKey: String?
        get() = read()[EDIT_KEY] as? String
        set(name) = change { it[EDIT_KEY] = name }

    /** Another key between Korean and English than the usual one, by GLFW's number; 0 for none. */
    var typingKey: Int
        get() = (read()[TYPING_KEY] as? Long ?: 0).toInt()
        set(key) = change { if (key == 0) it -= TYPING_KEY else it[TYPING_KEY] = key }

    /** What the game is written in; null for its own. */
    var font: FontChoice?
        get() {
            val said = read()[FONT] as? Map<*, *>
            fun number(name: String, usual: Int) = (said?.get(name) as? Number)?.toInt() ?: usual
            return (said?.get(NAME_OF_FONT) as? String)?.let { FontChoice(it, number(WEIGHT, 400), number(SIZE, 100), number(LIFT, 0)) }
        }
        set(font) = change {
            if (font == null) it -= FONT
            else it[FONT] = mapOf(NAME_OF_FONT to font.name, WEIGHT to font.weight, SIZE to font.size, LIFT to font.lift)
        }

    /** Null when nobody has said anything. */
    fun said(switch: Switch): Boolean? = read().let { root ->
        when (switch.id) {
            in names(root, ON) -> true
            in names(root, OFF) -> false
            else -> null
        }
    }

    /** For what is on or off by itself until somebody says something. */
    fun say(switch: Switch, isOn: Boolean) = change { root ->
        for ((list, isNamed) in listOf(ON to isOn, OFF to !isOn)) {
            val others = names(root, list) - switch.id
            root[list] = if (isNamed) others + switch.id else others
        }
    }

    private fun names(root: Map<*, *>, list: String) = (root[list] as? List<*>).orEmpty()

    var names: NameStyle
        get() = read()[NAMES].let { id -> NameStyle.values().firstOrNull { it.id != null && it.id == id } } ?: NameStyle.ALONE
        set(style) = change { if (style.id == null) it -= NAMES else it[NAMES] = style.id }

    /** Of what is usually on, the file names what is off, and the other way round. */
    fun isOn(id: String, isUsual: Boolean = true): Boolean {
        val isNamed = (read()[if (isUsual) OFF else ON] as? List<*>)?.contains(id) == true
        return isNamed != isUsual
    }

    fun isOn(switch: Switch) = isOn(switch.id, switch.isUsual)

    fun turn(switch: Switch, isOn: Boolean) = change { root ->
        val list = if (switch.isUsual) OFF else ON
        val others = (root[list] as? List<*>).orEmpty().filter { it != switch.id }
        root[list] = if (isOn == switch.isUsual) others else others + switch.id
    }

    @Synchronized
    private fun change(change: (MutableMap<Any?, Any?>) -> Unit) {
        val root = LinkedHashMap<Any?, Any?>(read())
        root.putIfAbsent("format", FORMAT)
        change(root)
        folder.write(NAME, StringBuilder().also { Json.write(root, it) }.toString().toByteArray())
    }

    private companion object {
        const val NAME = "settings.json"
        const val CHOSEN = "chosen"
        const val MODPACK = "modpack"
        const val MODS = "mods"
        const val KEY = "key"
        const val EDIT_KEY = "editKey"
        const val TYPING_KEY = "typingKey"
        const val NAMES = "names"
        const val FONT = "font"
        const val NAME_OF_FONT = "name"
        const val WEIGHT = "weight"
        const val SIZE = "size"
        const val LIFT = "lift"
        const val OFF = "off"
        const val ON = "on"
    }
}
