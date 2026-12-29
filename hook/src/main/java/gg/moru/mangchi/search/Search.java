package gg.moru.mangchi.search;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.text.GameLanguage;
import gg.moru.mangchi.text.LanguageFiles;
import gg.moru.mangchi.text.Original;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Called by the game's and the mods' classes where they look for a name. Each does what is done there without us, and
 * then finds what somebody has typed in another way: by the English name while the game is in another language, by the
 * first letters of a Korean one, without its blanks. {@link SearchRewriter} knows where that is.
 */
public final class Search {
    /** The field an index of the game or of a mod has ours in. */
    static final String BESIDE = "mangchi$names";
    private static final Pattern ANYTHING = Pattern.compile("(?s).*");

    private static volatile Log log;
    private static volatile Supplier<String> language = () -> null;
    private static volatile boolean isOn;
    private static volatile boolean isUp;
    /** Asked for one name after the other. */
    private static volatile Typed last;
    /** A name that JEI looks for itself, to find the thing it has already. */
    private static volatile String known;
    /** The language the dictionary is for with its code, and the dictionary once it is made. */
    private static volatile Object of;
    private static String code;
    private static volatile Dictionary dictionary;
    /** What was called something else in this language since the game is up, by keys, with a line for each. Only beside the game. */
    private static final Map<String, String> BEFORE = new HashMap<>();

    private Search() {}

    static void start(Supply translations) {
        log = translations.getLog();
        language = translations::getLanguage;
        // The game reads enough while it starts, and nobody searches yet.
        translations.whenUp(() -> {
            isUp = true;
            expect();
        });
        GameLanguage.whenUsed(Search::expect);
    }

    /** Has English read before somebody types, so that he finds everything with the first word. */
    private static void expect() {
        if (isUp && isOn) {
            dictionary();
        }
    }

    public static void show(boolean isOn) {
        Search.isOn = isOn;
    }

    // Where a mod compares each name with what was typed.

    /** {@code text.contains(typed)} */
    public static boolean contains(String text, CharSequence typed) {
        return text.contains(typed) || isIn(text, typed);
    }

    /** {@code StringUtils.contains(text, typed)} */
    public static boolean contains(CharSequence text, CharSequence typed) {
        return text != null && typed != null && (text.toString().contains(typed) || isIn(text, typed));
    }

    /** {@code StringUtils.containsIgnoreCase(text, typed)} */
    public static boolean containsIgnoreCase(CharSequence text, CharSequence typed) {
        return contains(text, typed, true);
    }

    /** {@code text.contains(typed, ignoreCase)} in Kotlin. */
    public static boolean contains(CharSequence text, CharSequence typed, boolean ignoresCase) {
        if (text == null || typed == null) {
            return false;
        }
        String all = text.toString();
        String part = typed.toString();
        for (int from = 0; from <= all.length() - part.length(); from++) {
            if (all.regionMatches(ignoresCase, from, part, 0, part.length())) {
                return true;
            }
        }
        return isIn(text, typed);
    }

    /** The same with what Kotlin puts in where nobody has said whether it does. */
    public static boolean contains(CharSequence text, CharSequence typed, boolean ignoresCase, int left, Object none) {
        return contains(text, typed, (left & 2) == 0 && ignoresCase);
    }

    /** {@code typed.matcher(text)} */
    public static Matcher matcher(Pattern typed, CharSequence text) {
        Matcher own = typed.matcher(text);
        if (!isOn || own.find()) {
            return own.reset();
        }
        String english = english(text);
        if (english != null) {
            Matcher other = typed.matcher(english);
            if (other.find()) {
                return other.reset();
            }
        }
        String name = name(typed.pattern());
        return name != null && isIn(text, name) ? ANYTHING.matcher(text) : own.reset();
    }

    /** What most people write where a pattern could be, with what a mod puts around it. Null for a real pattern. */
    private static String name(String pattern) {
        String name = pattern;
        if (name.startsWith(".*") && name.endsWith(".*") && name.length() > 4) {
            name = name.substring(2, name.length() - 2);
        }
        if (name.startsWith("\\Q") && name.indexOf("\\E") == name.length() - 2) {
            return name.substring(2, name.length() - 2);
        }
        for (int i = 0; i < name.length(); i++) {
            if ("\\^$.|?*+()[]{}".indexOf(name.charAt(i)) >= 0) {
                return null;
            }
        }
        return name;
    }

    /** {@code text.indexOf(typed)}, and the end of the text when it is there in another way. */
    public static int indexOf(String text, String typed) {
        int own = text.indexOf(typed);
        return own < 0 && isIn(text, typed) ? text.length() : own;
    }

    private static boolean isIn(CharSequence text, CharSequence typed) {
        if (!isOn || typed == known || text.length() > Index.LONGEST_NAME) {
            return false;
        }
        try {
            Typed asked = typed(typed.toString());
            if (asked == null || asked.isSyllable) {
                return false;
            }
            String name = text.toString();
            if (name.indexOf('\n') >= 0) {
                return false;
            }
            String english = asked.isLatin ? english(name) : null;
            if (asked.in(name) || english != null && asked.inBare(english)) {
                return true;
            }
            Dictionary dictionary = dictionary();
            String now = dictionary == null ? null : dictionary.now(name);
            return now != null && asked.in(now);
        } catch (RuntimeException problem) {
            stop(problem);
            return false;
        }
    }

    private static Typed typed(String text) {
        Typed typed = last;
        if (typed == null || !typed.text.equals(text)) {
            typed = Typed.of(text);
            last = typed;
        }
        return typed;
    }

    // Where the game or a mod has an index of all names.

    /** Has {@code index} keep its names beside it, as only one with names needs. It is new, and nothing is in it yet. */
    public static void names(Object index) {
        try {
            index.getClass().getField(BESIDE).set(index, new Index());
        } catch (ReflectiveOperationException | RuntimeException problem) {
            log.warn("things are found only as they are named", problem);
        }
    }

    /**
     * {@code index.add(thing, text)}
     *
     * @param beside what {@link #names} has given it, or null
     */
    public static void add(Object beside, Object thing, String text) {
        if (beside instanceof Index) {
            Index names = (Index) beside;
            // An item brings all lines that are said about it, and its name is the first. A group of recipes has more than one.
            if (thing != names.last() || !isItem(thing.getClass().getName())) {
                names.add(thing, text);
            }
        }
    }

    private static boolean isItem(String type) {
        return Names.is("item", type) || Names.is("old-item", type);
    }

    /** The same in JEI until 1.12, where a thing is a number. */
    public static void add(Object beside, String text, int thing) {
        if (beside instanceof Index) {
            ((Index) beside).add(thing, text);
        }
    }

    /**
     * {@code index.search(typed)}
     *
     * @param own what the index has found
     * @return the same and more, in the order in which all of it was added
     */
    public static List<?> found(List<?> own, Object beside, String typed) {
        Set<Object> found = Collections.newSetFromMap(new IdentityHashMap<>());
        if (!(beside instanceof Index) || !find((Index) beside, typed, own.isEmpty(), found::add)) {
            return own;
        }
        found.addAll(own);
        List<Object> all = new ArrayList<>(found.size());
        ((Index) beside).forEach(thing -> {
            if (found.remove(thing)) {
                all.add(thing);
            }
        });
        return all;
    }

    /** The same in JEI until 1.12. @param own gets what is found */
    public static void found(Collection<Object> own, Object beside, String typed) {
        if (beside instanceof Index) {
            find((Index) beside, typed, own.isEmpty(), own::add);
        }
    }

    /** JEI is about to look for a thing that it has, by its whole name. @return the same string */
    public static String known(String name) {
        known = name;
        return name;
    }

    /**
     * @param isNothing whether nobody has found anything yet: then even one syllable may be on its way to another
     * @return whether anything was found
     */
    static boolean find(Index names, String text, boolean isNothing, Consumer<Object> found) {
        if (!isOn || text == known) {
            return false;
        }
        try {
            Typed typed = typed(text);
            if (typed == null || typed.isSyllable && !isNothing) {
                return false;
            }
            boolean[] isAny = {false};
            names.find(typed, dictionary(), thing -> {
                isAny[0] = true;
                found.accept(thing);
            });
            return isAny[0];
        } catch (RuntimeException problem) {
            stop(problem);
            return false;
        }
    }

    // What names are called in English.

    private static String english(CharSequence name) {
        Dictionary dictionary = name.length() > Index.LONGEST_NAME ? null : dictionary();
        return dictionary == null ? null : dictionary.english(name.toString());
    }

    /** Null while there is none, and when the game is in English. */
    private static Dictionary dictionary() {
        Object on = Original.usual();
        if (on != of) {
            read(on);
        }
        return dictionary;
    }

    @SuppressWarnings("unchecked")
    private static synchronized void read(Object on) {
        if (on == of) {
            return;
        }
        Object before = of;
        String code = language.get();
        boolean isAnother = !(before instanceof Function) || !Objects.equals(code, Search.code);
        of = on;
        Search.code = code;
        dictionary = null;
        if (!(on instanceof Function) || code != null && code.startsWith("en_")) {
            return;
        }
        GameLanguage.beside(() -> {
            try {
                long start = System.nanoTime();
                Map<?, ?> english = LanguageFiles.englishRows();
                Function<String, ?> shown = (Function<String, ?>) on;
                if (isAnother) {
                    BEFORE.clear();
                } else {
                    remember(english, (Function<String, ?>) before, shown);
                }
                // Whoever changes one text after the other has another one by now.
                if (of != on) {
                    return;
                }
                Dictionary made = Dictionary.of(english, shown);
                BEFORE.forEach((key, names) -> {
                    Object name = english.get(key);
                    Object now = shown.apply(key);
                    if (name instanceof String && now instanceof String) {
                        for (String known : names.split("\n")) {
                            made.rename(known, (String) now, (String) name);
                        }
                    }
                });
                if (of == on) {
                    dictionary = made;
                    log.info(made.size() + " names are known in English too, after " + (System.nanoTime() - start) / 1_000_000 + " ms");
                }
            } catch (RuntimeException problem) {
                log.warn("nothing is found by its English name", problem);
            }
        });
    }

    /** An index that was made before has things as they were called then. */
    private static void remember(Map<?, ?> english, Function<String, ?> before, Function<String, ?> now) {
        for (Object row : english.keySet()) {
            String key = (String) row;
            Object name = before.apply(key);
            if (name instanceof String && !name.equals(now.apply(key)) && Dictionary.isName((String) name)) {
                BEFORE.merge(key, (String) name, Dictionary::both);
            }
        }
    }

    private static void stop(RuntimeException problem) {
        isOn = false;
        log.warn("things are found only as they are named", problem);
    }
}
