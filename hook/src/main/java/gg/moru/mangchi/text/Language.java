package gg.moru.mangchi.text;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * What a language that came on says in our rows. Who remembers what a text says in it remembers its number, so
 * that the rows can go when the next language comes.
 */
final class Language {
    /** One that was read while nobody wants our translations has this row. */
    private static final String OFF = "moru.off";
    private static final AtomicInteger COUNT = new AtomicInteger();
    static final Language NONE = new Language(Collections.emptyMap(), true);

    /** Never 0, and with room for what {@link EnglishNames} adds to it. */
    final int number = COUNT.addAndGet(4);
    /** Whether the texts in the code of mods are translated. That there are rows for them is known in any case. */
    final boolean hasCode;
    /**
     * Whether any of it is shown. What is read, sent or written meanwhile has to be known for ours all the same, or it would
     * not be translated later, or somebody's own name would be.
     */
    final boolean isShown;
    private final Map<String, String> rows;
    /** What is in the files of the modpack, whichever mod reads them. */
    final Dictionary dictionary;
    /** Made when the first text comes from somewhere else. */
    volatile Heard heard;

    Language(Map<String, String> rows, boolean hasCode) {
        this(rows, hasCode, true);
    }

    /** @param hasFiles whether a text is looked for in the modpack's files that nobody knows more of than what it says */
    Language(Map<String, String> rows, boolean hasCode, boolean hasFiles) {
        this.rows = rows;
        this.hasCode = hasCode;
        isShown = isShown(rows);
        dictionary = new Dictionary(hasFiles ? rows : Collections.emptyMap(), isShown);
    }

    static boolean isShown(Map<?, ?> rows) {
        return !rows.containsKey(OFF);
    }

    /** Null when there is nothing for it. */
    String get(String key) {
        return rows.get(key);
    }

    /** The same for who shows it. */
    String shown(String key) {
        return isShown ? get(key) : null;
    }

    Set<String> keys() {
        return rows.keySet();
    }
}
