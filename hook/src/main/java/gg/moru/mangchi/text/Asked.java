package gg.moru.mangchi.text;

import java.lang.reflect.Field;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * By which keys the game takes its texts to draw one frame. What it draws doesn't say that, and mods have the same words under
 * several of them, as for the name of a thing and for the title of its page. For that frame the game has another language, which
 * says the same and writes down what it is asked for. Whoever keeps what a text says asks again, for it is another one.
 */
public final class Asked {
    /** Null as long as nobody wants to know. Changed only on the game's thread. */
    private static volatile Asked now;
    private static boolean isBroken;

    private final CompletableFuture<Asked> drawn = new CompletableFuture<>();
    private final List<String> keys = new ArrayList<>();
    /** How many there were when the screen began; -1 before that, and where a mod draws all of a screen by itself. */
    private int before = -1;
    private Runnable end;

    private Asked() {}

    /**
     * @param isInTooltip whether it is for something in a tooltip
     * @return the keys of the frame that comes next, the likeliest first; none when they cannot be known
     */
    static CompletableFuture<List<String>> next(boolean isInTooltip) {
        if (now == null && !isBroken) {
            try {
                Asked asked = new Asked();
                asked.begin(GameLanguage.on());
                now = asked;
            } catch (ReflectiveOperationException | RuntimeException problem) {
                isBroken = true;
                GameLanguage.log().warn("of texts that say the same nobody knows which one is drawn", problem);
            }
        }
        return now == null ? CompletableFuture.completedFuture(Collections.emptyList()) : now.drawn.thenApply(asked -> asked.likeliest(isInTooltip));
    }

    private void begin(Object language) throws ReflectiveOperationException {
        if (language instanceof Rows) {
            end = ((Rows) language).through(Noted::new);
            return;
        }
        Map<Field, Object> others = new LinkedHashMap<>();
        for (Field place : Original.places(language)) {
            others.put(place, Edited.like(place.get(null), Noted::new, Noted::new));
        }
        List<Runnable> ends = new ArrayList<>();
        for (Map.Entry<Field, Object> other : others.entrySet()) {
            ends.add(exchange(other.getKey(), null, other.getValue()));
        }
        end = () -> ends.forEach(Runnable::run);
    }

    /**
     * Something else stands in a field of the game's for a while. Nobody is told.
     *
     * @param of null for a static field
     * @return ends it, unless the game has put something else there by then
     */
    public static Runnable exchange(Field place, Object of, Object other) throws IllegalAccessException {
        Object last = place.get(of);
        place.set(of, other);
        return () -> {
            try {
                if (place.get(of) == other) {
                    place.set(of, last);
                }
            } catch (IllegalAccessException impossible) {
                throw new IllegalStateException(impossible);
            }
        };
    }

    /** A screen is about to be drawn, perhaps over another one. */
    static void drawing() {
        Asked asked = now;
        if (asked != null && asked.before < 0) {
            asked.before = asked.keys.size();
        }
    }

    /** A frame is done. */
    static void done() {
        Asked asked = now;
        if (asked != null) {
            now = null;
            asked.end.run();
            asked.drawn.complete(asked);
        }
    }

    /** A tooltip comes after all else of a screen, and what is written over the world before that. */
    private List<String> likeliest(boolean isInTooltip) {
        int before = Math.max(0, this.before);
        List<String> likeliest = new ArrayList<>(keys.subList(before, keys.size()));
        if (isInTooltip) {
            Collections.reverse(likeliest);
        }
        likeliest.addAll(keys.subList(0, before));
        return new ArrayList<>(new LinkedHashSet<>(likeliest));
    }

    /** Rows that write down which of them are taken. */
    private final class Noted<T> extends AbstractMap<String, T> {
        private final Map<String, T> rows;

        Noted(Map<String, T> rows) {
            this.rows = rows;
        }

        @Override
        public T get(Object key) {
            T row = rows.get(key);
            if (row != null && now == Asked.this && Drawn.isHere()) {
                keys.add((String) key);
            }
            return row;
        }

        @Override
        public boolean containsKey(Object key) {
            return rows.containsKey(key);
        }

        /** Some mods put more into the game's own. */
        @Override
        public T put(String key, T row) {
            return rows.put(key, row);
        }

        @Override
        public Set<Entry<String, T>> entrySet() {
            return rows.entrySet();
        }
    }
}
