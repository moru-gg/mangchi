package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Phrase;
import gg.moru.mangchi.core.SourceHash;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Texts that come from somewhere else: a data pack, the world, a server. Nothing is left of them but what they say,
 * so one is taken for the modpack's or a mod's when it says the same, and in more than a word. A mod's text with
 * values in it may say the same for all but the values. Whatever else comes stays as it is.
 */
final class Heard {
    private static final int KEPT = 4096;
    /** Stands for one that is not ours. */
    private static final String OTHER = new String("");

    /** The texts in the mods' code, in English, by mod and key. */
    private static volatile Supplier<Map<String, Map<String, String>>> mods = Collections::emptyMap;

    private final Language language;
    private final Map<String, Map<String, String>> english;
    /** The keys of what is translated, by the hash of the English. */
    private final Map<String, String> keys = new HashMap<>();
    /** By the word they are looked for with. */
    private final Map<String, List<Frame>> frames = new HashMap<>();
    /** The translation of what came: the game reads the name of an item again for every picture. */
    private final Map<String, String> known = new ConcurrentHashMap<>();

    private Heard(Language language, Map<String, Map<String, String>> english) {
        this.language = language;
        this.english = english;
        for (String key : language.keys()) {
            int hash = key.lastIndexOf('.') + 1;
            if (key.startsWith(Source.ON_SIGN)) {
                continue;
            }
            String mod = key.substring(Math.min(key.indexOf('.') + 1, hash - 1), hash - 1);
            String text = english.getOrDefault(mod, Collections.emptyMap()).get(key);
            if (text == null || !text.equals(language.get(key))) {
                keys.merge(key.substring(hash), key, Heard::first);
            }
        }
        english.forEach((mod, texts) -> texts.forEach((key, text) -> {
            Frame frame = Frame.of(mod, text, language.get(key));
            if (frame != null) {
                frames.computeIfAbsent(frame.word, unknown -> new ArrayList<>()).add(frame);
            }
        }));
    }

    /** The modpack knows best what it says; which of two mods it is makes no difference, but is always the same one. */
    private static String first(String key, String other) {
        boolean isModpacks = key.startsWith(Source.OF_MODPACK);
        return isModpacks || !other.startsWith(Source.OF_MODPACK) && key.compareTo(other) < 0 ? key : other;
    }

    static void from(Supplier<Map<String, Map<String, String>>> texts) {
        mods = texts;
    }

    static Map<String, Map<String, String>> english() {
        return mods.get();
    }

    static Heard in(Language language) {
        Map<String, Map<String, String>> english = english();
        Heard heard = language.heard;
        if (heard == null || heard.english != english) {
            heard = new Heard(language, english);
            language.heard = heard;
        }
        return heard;
    }

    /**
     * A string that says the same as {@code text}, with a mark if it is one of ours. It is another one every time, for where
     * it stands may tell more of it: {@link Kept}.
     */
    String read(String text) {
        // Before there is a language, any may turn out to be ours.
        boolean isWhole = language == Language.NONE ? Phrase.isOne(text) : row(text) != null;
        if (!isWhole && !language.dictionary.knows(text)) {
            return text;
        }
        String own = new String(text);
        new Origin.Read(own, isWhole);
        return own;
    }

    /** Null for what is not ours, or has no translation, and for a mod's while nobody wants those translated. */
    String translated(String text) {
        String row = language.isShown ? row(text) : null;
        return row == null || language.hasCode ? row : language.get(Source.OF_MODPACK + SourceHash.hex(text));
    }

    boolean knows(String text) {
        return row(text) != null;
    }

    private String row(String text) {
        if (text.length() > Origin.LONGEST) {
            return null;
        }
        String row = known.get(text);
        if (row == null) {
            row = look(text);
            if (known.size() >= KEPT) {
                known.clear();
            }
            known.put(text, row == null ? OTHER : row);
        }
        return row == OTHER ? null : row;
    }

    private String look(String text) {
        if (text.isEmpty() || Named.isOne(text)) {
            return null;
        }
        String hash = SourceHash.hex(text);
        if (!Phrase.isOne(text)) {
            return language.get(Source.WORD + hash);
        }
        String key = keys.get(hash);
        return key == null ? filled(text) : language.get(key);
    }

    /** The translation of the frame that has the most of its own in {@code text}, with the values from there. */
    private String filled(String text) {
        Frame best = null;
        String[] values = null;
        for (int start = Frame.nextWord(text, 0), end; start < text.length(); start = Frame.nextWord(text, end)) {
            end = Frame.endOfWord(text, start);
            for (Frame frame : frames.getOrDefault(text.substring(start, end), Collections.emptyList())) {
                String[] found = best == null || frame.letters > best.letters ? frame.values(text) : null;
                if (found != null) {
                    best = frame;
                    values = found;
                }
            }
        }
        if (best == null) {
            return null;
        }
        for (int i = 0; i < values.length; i++) {
            // One word is enough here, as it is this mod that has put it there.
            String own = values[i] == null ? null : language.get(Source.key(best.mod, values[i]));
            values[i] = own == null ? values[i] : own;
        }
        return best.filled(values);
    }
}
