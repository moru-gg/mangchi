package gg.moru.mangchi.text;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Those of the texts in the mods' code that look like names for the program: {@code stop}. Somebody has seen
 * them go to the screen, so they are texts even where there is no language yet that has a row for them.
 */
final class SmallWords {
    private static volatile SmallWords last = new SmallWords(Collections.emptyMap());

    private final Map<String, Map<String, String>> english;
    private final Map<String, Set<String>> words = new HashMap<>();

    private SmallWords(Map<String, Map<String, String>> english) {
        this.english = english;
        english.forEach((mod, texts) -> {
            for (String text : texts.values()) {
                if (!Source.reads(text)) {
                    words.computeIfAbsent(mod, unknown -> new HashSet<>()).add(text);
                }
            }
        });
    }

    static boolean has(String mod, String text) {
        Map<String, Map<String, String>> english = Heard.english();
        SmallWords known = last;
        if (known.english != english) {
            known = new SmallWords(english);
            last = known;
        }
        return known.words.getOrDefault(mod, Collections.emptySet()).contains(text);
    }
}
