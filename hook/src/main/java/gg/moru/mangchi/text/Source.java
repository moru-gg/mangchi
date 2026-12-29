package gg.moru.mangchi.text;

import gg.moru.mangchi.core.SourceHash;

/** An English text as a mod's class has it, and the row it has in the language files. */
final class Source {
    static final String OF_MODPACK = "moru.shown.";
    /** Has the same translation, for one word that is known by itself where the game reads a text. */
    static final String WORD = "moru.word.";
    /** Says that a sign in a building has the two lines whose hash follows. */
    static final String ON_SIGN = "moru.sign.";

    /** With {@code %s} where a value goes: {@code Speed: %s} for {@code "Speed: " + speed}. */
    final String text;
    /** Whose it is. */
    final String mod;
    private final String key;

    /** What it says in the language it was last asked for in, and whether that one has a row for it. */
    private String shown;
    private boolean isRow;
    private volatile int language;

    Source(String mod, String text) {
        this.text = text;
        this.mod = mod;
        this.key = key(mod, text);
    }

    static String key(String mod, String text) {
        return "moru." + mod + "." + SourceHash.hex(text);
    }

    /** A text that is in a file of the modpack and not in the code of a mod. */
    static Source ofModpack(String text) {
        return new Source("shown", text);
    }

    /** The translation in {@code language}, or null. */
    String in(Language language) {
        look(language);
        return shown;
    }

    private void look(Language language) {
        if (this.language != language.number) {
            String row = language.get(key);
            isRow = row != null;
            shown = language.isShown && (language.hasCode || key.startsWith(OF_MODPACK)) ? row : null;
            this.language = language.number;
        }
    }

    /**
     * What {@code language} has for a text made of this one with its value in it. Few mods have such rows: those
     * that make the value of a name in their code, as in {@code Common Bounty}.
     */
    String with(Language language, String string) {
        return language.hasCode ? language.shown(key(mod, string)) : null;
    }

    /**
     * Whether the language that is on has it, in English or translated. The finder has a row for what is on its
     * way to the screen, so what has none is not worth remembering. Before there is a language, all may have.
     */
    boolean isRow() {
        Language language = Drawn.language();
        look(language);
        return isRow || language == Language.NONE;
    }

    /**
     * Whether a mod's constant is worth a mark. A small word by itself looks like a name; that it is a text shows
     * only where there is a row for it. Mods that make their screens at the start have no language for that yet.
     */
    static boolean reads(String mod, String text) {
        Language language = Drawn.language();
        return reads(text) || !text.isEmpty()
                && (language == Language.NONE ? SmallWords.has(mod, text) : language.get(key(mod, text)) != null);
    }

    /** Whether somebody could read it: two letters in a row, in any script, and not a name for the program. */
    static boolean reads(String text) {
        if (isName(text)) {
            return false;
        }
        for (int i = 1; i < text.length(); i++) {
            if (Character.isLetter(text.charAt(i)) && Character.isLetter(text.charAt(i - 1))) {
                return true;
            }
        }
        return false;
    }

    /** Whether it is one word as only programs write it: {@code BlockEntityTag}, {@code LOG_LEVEL}, {@code foo.Bar}. */
    static boolean isCode(String text) {
        boolean isCode = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c <= ' ' || c > '~') {
                return false;
            }
            boolean isInside = i > 0 && i + 1 < text.length() && Character.isLetterOrDigit(text.charAt(i + 1));
            isCode |= c == '_' || c == '/' || c == '$' || isInside && (c == '.' || c == ':')
                    || i > 0 && Character.isUpperCase(c) && Character.isLowerCase(text.charAt(i - 1));
        }
        return isCode;
    }

    /** Whether a joined text may have a text in it: a word of its own, or a value that is one. */
    static boolean isFrame(String recipe) {
        return !isName(recipe) || recipe.replace("\1", "").isEmpty();
    }

    /** Only small letters and digits, and no space between them: {@code textures/gui/\1.png}. */
    private static boolean isName(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c < 'a' || c > 'z') && (c < '0' || c > '9') && "_-./:#\1".indexOf(c) < 0) {
                return false;
            }
        }
        return true;
    }
}
