package gg.moru.mangchi.text;

import gg.moru.mangchi.core.SourceHash;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * What the player has called something, where the modpack has a text that says the same. From then on that text is his:
 * nobody can tell the two of them apart on an item or on a sign. Only a hash of it is kept.
 */
public final class Named {
    private static final Set<String> HASHES = ConcurrentHashMap.newKeySet();
    private static volatile Consumer<Collection<String>> keep = hashes -> {};

    private Named() {}

    /** @param keep gets all of them when there is another one */
    static void start(Collection<String> known, Consumer<Collection<String>> keep) {
        HASHES.clear();
        HASHES.addAll(known);
        Named.keep = keep;
    }

    static boolean has(String hash) {
        return !HASHES.isEmpty() && HASHES.contains(hash);
    }

    /** Whether the player has written just this, whoever else says the same. */
    static boolean isOne(String text) {
        return !HASHES.isEmpty() && HASHES.contains(SourceHash.hex(text));
    }

    // Called by the game where a player gives something a name, and where what he has written goes to the server.

    public static void give(String name) {
        if (note(name)) {
            change();
        }
    }

    /** The title of a book, which one that is only kept has not. */
    public static void give(Optional<?> title) {
        title.ifPresent(text -> give(String.valueOf(text)));
    }

    /** All the lines of a sign, or the pages of a book. */
    public static void give(List<?> texts) {
        boolean isNew = false;
        for (Object text : texts) {
            isNew |= note(String.valueOf(text));
        }
        if (isNew) {
            change();
        }
    }

    /** The lines of a sign as components. */
    public static void give(Object[] lines) {
        List<String> texts = new ArrayList<>();
        for (Object line : lines) {
            String text = Literals.in(line);
            if (text != null) {
                texts.add(text);
            }
        }
        give(texts);
    }

    /** What the screen of a book has in it. @param pages in 1.12 a list of the game's own */
    public static void give(Object pages, String title) {
        List<Object> texts = new ArrayList<>(Collections.singletonList(title.trim()));
        if (pages instanceof List) {
            texts.addAll((List<?>) pages);
        } else if (pages != null) {
            Kept.addAll(texts, pages);
        }
        give(texts);
    }

    /** The game cuts a page into its lines before it shows them, so each of those is his too. */
    private static boolean note(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        boolean isNew = Drawn.isOurs(text) && HASHES.add(SourceHash.hex(text));
        if (text.indexOf('\n') >= 0) {
            for (String line : text.split("\n")) {
                isNew |= note(line);
            }
        }
        return isNew;
    }

    private static void change() {
        keep.accept(HASHES);
        GameLanguage.useAgain();
    }
}
