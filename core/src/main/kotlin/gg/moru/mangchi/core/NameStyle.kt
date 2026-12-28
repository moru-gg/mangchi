package gg.moru.mangchi.core

/** How the names of things are shown. */
enum class NameStyle(internal val id: String?) {
    ALONE(null),

    /** `다이아몬드 (Diamond)`, wherever there is room for it. */
    BESIDE("beside"),

    /** The English one on a line of its own below the name of an item. */
    BELOW("below"),
}
