package gg.moru.mangchi.search;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * The names a mod or the game has put into an index of its own, beside that and in the same order. It is gone through from
 * one end to the other for what the index can't find, which takes less than a frame even for a large modpack, and nothing
 * has to be made for it before somebody types.
 */
final class Index {
    /** What is longer is a text, and the first letters of three syllables are somewhere in any text. */
    static final int LONGEST_NAME = 80;

    private final List<Object> things = new ArrayList<>();
    /** Null for what is no name; the thing keeps its place. */
    private final List<String> names = new ArrayList<>();
    /** The names in English, and what the things are called by now, as far as somebody has looked for that. */
    private String[] english = {};
    private String[] renamed = {};
    private Dictionary dictionary;

    void add(Object thing, String name) {
        String last = names.isEmpty() ? null : names.get(names.size() - 1);
        things.add(thing);
        // A thousand enchanted books have one name, and one is enough of it.
        names.add(name.equals(last) ? last : name.length() > LONGEST_NAME ? null : name);
    }

    /** Null when there is none yet. */
    Object last() {
        return things.isEmpty() ? null : things.get(things.size() - 1);
    }

    void removeAll(Collection<?> gone) {
        Set<Object> all = Collections.newSetFromMap(new IdentityHashMap<>());
        all.addAll(gone);
        int kept = 0;
        for (int i = 0; i < things.size(); i++) {
            if (!all.contains(things.get(i))) {
                things.set(kept, things.get(i));
                names.set(kept++, names.get(i));
            }
        }
        things.subList(kept, things.size()).clear();
        names.subList(kept, names.size()).clear();
        dictionary = null;
    }

    /** All that are here, each once. */
    void forEach(Consumer<Object> action) {
        things.forEach(action);
    }

    /** @param dictionary null while there is none, or none is needed */
    void find(Typed typed, Dictionary dictionary, Consumer<Object> found) {
        if (this.dictionary != dictionary) {
            this.dictionary = dictionary;
            english = new String[0];
            renamed = new String[0];
        }
        String[] english = null;
        String[] renamed = null;
        if (typed.isLatin && dictionary != null) {
            this.english = english = filled(this.english, dictionary::english);
        }
        if (dictionary != null && dictionary.hasRenamed()) {
            this.renamed = renamed = filled(this.renamed, dictionary::now);
        }
        String last = null;
        boolean isIn = false;
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            if (name == null) {
                continue;
            }
            if (name != last) {
                last = name;
                isIn = typed.in(name) || english != null && english[i] != null && typed.inBare(english[i])
                        || renamed != null && renamed[i] != null && typed.in(renamed[i]);
            }
            if (isIn) {
                found.accept(things.get(i));
            }
        }
    }

    /** @param known what others say for the first of the names */
    private String[] filled(String[] known, UnaryOperator<String> other) {
        if (known.length == names.size()) {
            return known;
        }
        String[] all = Arrays.copyOf(known, names.size());
        for (int i = known.length; i < all.length; i++) {
            String name = names.get(i);
            all[i] = i > 0 && name == names.get(i - 1) ? all[i - 1] : name == null ? null : other.apply(name);
        }
        return all;
    }
}
