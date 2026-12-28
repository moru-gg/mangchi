package gg.moru.mangchi.core

/** A text without a key is found again by what it says. One word may be anybody's, such as the name a player gives a chest. */
object Phrase {
    /** Whether [text] has two words or more. In writing without spaces, as Chinese is, five letters are more than one. */
    @JvmStatic
    fun isOne(text: String): Boolean {
        var words = 0
        var signs = 0
        var inWord = false
        var at = 0
        while (at < text.length) {
            val c = text[at++]
            if (c == '\u00A7') {
                // The letter behind it is a color.
                at++
                continue
            }
            val isLetter = Character.isLetter(c)
            if (isLetter && !inWord) words++
            if (isLetter && Character.getType(c) == Character.OTHER_LETTER.toInt() && c !in '\uAC00'..'\uD7A3') signs++
            inWord = isLetter || inWord && !Character.isWhitespace(c)
        }
        return words > 1 || signs > 4
    }
}
