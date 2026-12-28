package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Edit;
import gg.moru.mangchi.core.Edits;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.core.Translator;
import gg.moru.mangchi.hook.Names;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * What the player has changed by hand, over all that his language has from anybody else. For each change the game gets another
 * language, like the one it has but for these rows: whoever keeps what a text says looks again then, and no file is read.
 */
public final class Edited {
    /** Null as long as the player has never turned it on. */
    private static volatile Supply translations;
    private static volatile GameRows all;
    /** What English says for the texts that are changed, and which English that was. */
    private static Map<String, String> english = Collections.emptyMap();
    private static Object of;
    private static volatile int times;
    private static volatile boolean isLooking;
    private static volatile boolean isBroken;

    private Edited() {}

    /** Nothing of this is there before the player has turned it on and his texts are read. */
    public static void from(Supply translations) {
        GameRows all = new GameRows(translations);
        translations.whenEdited(() -> {
            begin(translations, all);
            turn();
        });
        translations.setTexts(all);
    }

    private static synchronized void begin(Supply translations, GameRows all) {
        if (Edited.translations == null) {
            // Whoever else knows more rows has said so by now, and these go over theirs too.
            GameLanguage.whenRead(Edited::read);
            GameLanguage.whenUsed(Edited::follow);
        }
        Edited.all = all;
        Edited.translations = translations;
    }

    /** Something was turned on or off, or there is another text. */
    public static void turn() {
        if (translations != null) {
            GameLanguage.run(Edited::follow);
        }
    }

    /** Those for the language that the game has read last; none while they are turned off. */
    private static Edits edits() {
        Translator translator = translations.getTranslator();
        return translator == null || !LanguageFiles.isIn(translator.getEdits().getLanguage()) ? null : translator.getEdits();
    }

    /** The player's language is read. @param rows what it has from all others */
    @SuppressWarnings("unchecked")
    private static Map<?, ?> read(Map<?, ?> rows) {
        Edits edits = LanguageFiles.isPlayers() ? edits() : null;
        if (edits == null) {
            return rows;
        }
        Map<String, String> own = known(edits, LanguageFiles.englishIfHere());
        return own.isEmpty() ? rows : new Over<>(own, (Map<String, String>) rows);
    }

    /** Has the game show what is changed now, if it does not do that already. On its thread. */
    private static void follow() {
        Object language = Original.usual();
        if (isBroken || language == null) {
            return;
        }
        Edits edits = edits();
        Map<String, String> own = edits == null ? Collections.emptyMap() : known(edits, LanguageFiles.englishIfHere());
        try {
            if (!own.equals(own(language))) {
                GameLanguage.know(own.keySet());
                Original.change(with(language, own), GameLanguage.log());
                if (!own.equals(own(Original.usual()))) {
                    throw new IllegalStateException("something else is on than " + language.getClass());
                }
                times++;
                all.show(own);
            }
        } catch (ReflectiveOperationException | RuntimeException problem) {
            stop(problem);
        }
        if (edits != null && !isAllKnown(edits) && !isLooking) {
            isLooking = true;
            GameLanguage.beside(() -> {
                try {
                    known(edits, LanguageFiles.englishRows());
                } catch (RuntimeException problem) {
                    stop(problem);
                }
                isLooking = false;
                turn();
            });
        }
    }

    private static void stop(Exception problem) {
        isBroken = true;
        GameLanguage.log().warn("what is changed by hand is seen after the next start", problem);
    }

    /**
     * What is to be shown of these, as far as anybody knows what they are in English now. That is in no language but English, and
     * to read it takes a second for a large modpack.
     *
     * @param rows of English; null while they are not here
     */
    private static synchronized Map<String, String> known(Edits edits, Map<?, ?> rows) {
        Object now = LanguageFiles.whichEnglish();
        if (of != now) {
            of = now;
            english = Collections.emptyMap();
        }
        if (rows != null && !isAllKnown(edits)) {
            Map<String, String> more = new HashMap<>();
            for (Edit edit : edits.getAll()) {
                more.put(edit.getKey(), (String) rows.get(edit.getKey()));
            }
            english = more;
        }
        return edits.shown(english::get);
    }

    private static synchronized boolean isAllKnown(Edits edits) {
        for (Edit edit : edits.getAll()) {
            if (!english.containsKey(edit.getKey()) && !edit.getKey().startsWith("moru.")) {
                return false;
            }
        }
        return true;
    }

    /** How often something was changed by hand since the start, for who has made something of what the texts said. */
    public static int times() {
        return times;
    }

    /** What is changed by hand in the language that the player has. */
    static Map<String, String> own() throws ReflectiveOperationException {
        return own(Original.usual());
    }

    private static Map<String, String> own(Object language) throws ReflectiveOperationException {
        return own(rows(language));
    }

    public static Map<String, String> own(Map<String, String> rows) {
        return rows instanceof Over ? ((Over<String>) rows).own : Collections.emptyMap();
    }

    /** What that language says without it. */
    static Map<String, String> under() throws ReflectiveOperationException {
        return under(rows(Original.usual()));
    }

    /** What was there for the texts that are changed by hand, by their keys. Whoever has an index of names still has those. */
    public static Map<String, String> before() {
        Map<String, String> before = new HashMap<>();
        try {
            Map<String, String> rows = translations == null ? Collections.emptyMap() : rows(Original.usual());
            for (String key : own(rows).keySet()) {
                before.put(key, under(rows).getOrDefault(key, ""));
            }
        } catch (ReflectiveOperationException unknown) {
            // Then nothing is over it either.
        }
        return before;
    }

    /** What these rows are without those that are changed by hand. */
    @SuppressWarnings("unchecked")
    public static <M extends Map<?, ?>> M under(M rows) {
        return rows instanceof Over ? (M) ((Over<?>) rows).under : rows;
    }

    /** What a language says. One that a mod has put around the game's knows that one. */
    @SuppressWarnings("unchecked")
    private static Map<String, String> rows(Object language) throws ReflectiveOperationException {
        if (language instanceof Rows) {
            return ((Rows) language).rows();
        }
        for (Field field : fields(language.getClass())) {
            Object value = field.get(language);
            if (areRows(value)) {
                return (Map<String, String>) value;
            }
            if (Names.type("language", language).isInstance(value)) {
                return rows(value);
            }
        }
        throw new NoSuchFieldException(language.getClass() + " has no rows");
    }

    /** A language like this one with {@code own} over what it has from others. */
    private static Object with(Object language, Map<String, String> own) throws ReflectiveOperationException {
        if (language instanceof Rows) {
            return ((Rows) language).with(over(((Rows) language).rows(), own));
        }
        return like(language, rows -> over(rows, own), value -> {
            Map<String, Object> parts = under(value);
            Map<String, Object> gone = new HashMap<>();
            own.keySet().stream().filter(parts::containsKey).forEach(key -> gone.put(key, null));
            return over(parts, gone);
        });
    }

    /**
     * A language like this one but for its rows.
     *
     * @param parts for rows that are made of parts: NeoForge has some, and looks for one of those first
     */
    @SuppressWarnings("unchecked")
    static Object like(Object language, UnaryOperator<Map<String, String>> rows, UnaryOperator<Map<String, Object>> parts)
            throws ReflectiveOperationException {
        Object next = blank(language.getClass());
        for (Field field : fields(language.getClass())) {
            Object value = field.get(language);
            if (areRows(value)) {
                value = rows.apply((Map<String, String>) value);
            } else if (Names.type("language", language).isInstance(value)) {
                value = like(value, rows, parts);
            } else if (value instanceof Map) {
                value = parts.apply((Map<String, Object>) value);
            }
            field.set(next, value);
        }
        return next;
    }

    /** These rows with {@code own} over them, and with none that were over them before. */
    public static <T> Map<String, T> over(Map<String, T> rows, Map<String, T> own) {
        return own.isEmpty() ? under(rows) : new Over<>(own, under(rows));
    }

    /** Whether it is a map of texts. */
    private static boolean areRows(Object value) {
        return value instanceof Map && !((Map<?, ?>) value).isEmpty() && ((Map<?, ?>) value).values().iterator().next() instanceof String;
    }

    private static List<Field> fields(Class<?> of) {
        List<Field> fields = new ArrayList<>();
        for (Class<?> type = of; type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    fields.add(field);
                }
            }
        }
        return fields;
    }

    /** An object with nothing in it yet. By its constructor the game and other mods would go through all rows once more. */
    private static Object blank(Class<?> type) throws ReflectiveOperationException {
        // No Java since 8 is without it, but none has it among its own things.
        Class<?> factory = Class.forName("sun.reflect.ReflectionFactory", true, null);
        Constructor<?> constructor = (Constructor<?>) factory.getMethod("newConstructorForSerialization", Class.class, Constructor.class)
                .invoke(factory.getMethod("getReflectionFactory").invoke(null), type, Object.class.getConstructor());
        return constructor.newInstance();
    }

    /** Rows with others over them, which are looked up and not copied: a large modpack has two hundred thousand. */
    private static final class Over<T> extends AbstractMap<String, T> {
        /** With null for what is not to be found any more. */
        final Map<String, T> own;
        final Map<String, T> under;

        Over(Map<String, T> own, Map<String, T> under) {
            this.own = own;
            this.under = under;
        }

        @Override
        public T get(Object key) {
            return own.containsKey(key) ? own.get(key) : under.get(key);
        }

        @Override
        public boolean containsKey(Object key) {
            return get(key) != null;
        }

        /** Some mods put more into the game's own. */
        @Override
        public T put(String key, T value) {
            return under.put(key, value);
        }

        @Override
        public Set<Entry<String, T>> entrySet() {
            return new AbstractSet<Entry<String, T>>() {
                @Override
                public Iterator<Entry<String, T>> iterator() {
                    return Stream.concat(
                            own.entrySet().stream().filter(row -> row.getValue() != null),
                            under.entrySet().stream().filter(row -> !own.containsKey(row.getKey()))).iterator();
                }

                @Override
                public int size() {
                    int size = under.size();
                    for (Entry<String, T> row : own.entrySet()) {
                        size += (row.getValue() == null ? 0 : 1) - (under.containsKey(row.getKey()) ? 1 : 0);
                    }
                    return size;
                }
            };
        }
    }
}
