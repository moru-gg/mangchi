package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Packs;
import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.ref.SoftReference;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.Collections;
import java.util.ConcurrentModificationException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the game reads its language from. For a large modpack that takes a second, so when there are other
 * translations it is read here while the game goes on, and the game finds it done.
 */
public final class LanguageFiles {
    private static volatile LanguageFiles last;
    /** What the game gets without reading it. Only on its thread. */
    private static Object done;
    /** What the language of the game has, which holds it. This and the next two only by who reads. */
    private static WeakReference<Map<?, ?>> rows = new WeakReference<>(null);
    private static Map<?, ?> rowsOfEnglish;
    private static boolean isEnglish;

    private final MethodHandle game;
    /** The packs, the languages, the later over the earlier, and from 1.19.4 on whether it goes from right to left. */
    private final Object[] arguments;
    private volatile SoftReference<Read> english = new SoftReference<>(null);
    /** The same object for as long as English is the same. */
    private Object ofEnglish = this;
    /** It may be gone again since, when there was no room for it. */
    private volatile boolean hadEnglish;

    private LanguageFiles(MethodHandle game, Object[] arguments) {
        this.game = game;
        this.arguments = arguments;
    }

    /** Links the call by which the game reads its language; {@code game} is what it called. */
    public static CallSite load(MethodHandles.Lookup caller, String name, MethodType type, MethodHandle game)
            throws ReflectiveOperationException {
        MethodType plain = MethodType.methodType(Object.class, Object[].class);
        int count = type.parameterCount();
        MethodHandle load = MethodHandles.lookup()
                .findStatic(LanguageFiles.class, "load", plain.insertParameterTypes(0, MethodHandle.class));
        return new ConstantCallSite(load.bindTo(game.asSpreader(Object[].class, count).asType(plain))
                .asCollector(Object[].class, count).asType(type));
    }

    /** The language of these {@code arguments} for the game, which would call {@code game} with them itself. */
    public static Object load(MethodHandle game, Object[] arguments) {
        LanguageFiles before = last;
        LanguageFiles files = new LanguageFiles(game, arguments);
        last = files;
        if (done != null && Arrays.equals(before.arguments, arguments)) {
            // English is as it was.
            files.english = before.english;
            files.ofEnglish = before.ofEnglish;
            return done;
        }
        Object language = files.load();
        English.readAgain();
        return language;
    }

    /** Whether the game gets a language now that was read beside it, and nothing else is read again. */
    public static boolean isGiven() {
        return done != null;
    }

    /** Null before the game has read any. */
    static LanguageFiles last() {
        return last;
    }

    /** The game's language as the files have it now. */
    Object load() {
        return read(arguments, false).language;
    }

    private Read read(Object[] arguments, boolean isEnglish) {
        // One after the other: some mods keep what has been read so far in one place, as Language Reload does.
        synchronized (LanguageFiles.class) {
            LanguageFiles.isEnglish = isEnglish;
            try {
                return new Read(readNow(arguments), rowsOfEnglish);
            } finally {
                rowsOfEnglish = null;
            }
        }
    }

    /**
     * English has the keys of the game's language, and its texts where nobody has translated them. It takes those from
     * there, which leaves about half of what it would need.
     *
     * @param read what a language has that is read now, perhaps by a mod for itself
     * @return the same
     */
    static Map<?, ?> sharing(Map<?, ?> read) {
        if (!Thread.holdsLock(LanguageFiles.class)) {
            return read;
        }
        if (!isEnglish) {
            rows = new WeakReference<>(Edited.under(read));
            return read;
        }
        rowsOfEnglish = read;
        Map<?, ?> game = rows.get();
        if (game == null) {
            return read;
        }
        Map<Object, Object> all = new HashMap<>(read.size() * 4 / 3 + 1);
        try {
            game.forEach((key, now) -> {
                Object text = read.get(key);
                if (text != null) {
                    all.put(key, text.equals(now) ? now : text);
                }
            });
        } catch (ConcurrentModificationException inUse) {
            // Some mods put more into the game's own.
            return read;
        }
        read.forEach(all::putIfAbsent);
        rowsOfEnglish = all;
        return all;
    }

    /** Whether the language that the player has is read right now by this thread, and not another one beside it. */
    static boolean isPlayers() {
        return Thread.holdsLock(LanguageFiles.class) && !isEnglish;
    }

    /** Whether the game has read this language last. @param code {@code ko_kr} */
    static boolean isIn(String code) {
        LanguageFiles files = last;
        if (files == null) {
            return false;
        }
        List<?> languages = (List<?>) files.arguments[1];
        Object language = languages.get(languages.size() - 1);
        try {
            // Named by a library of Mojang's, and so the same everywhere.
            return code.equalsIgnoreCase((String) (language instanceof String ? language : language.getClass().getMethod("getCode").invoke(language)));
        } catch (ReflectiveOperationException changed) {
            return false;
        }
    }

    private Object readNow(Object[] arguments) {
        try {
            return game.invokeExact(arguments);
        } catch (RuntimeException | Error problem) {
            throw problem;
        } catch (Throwable checked) {
            throw new IllegalStateException(checked);
        }
    }

    /** Kept for as long as there is room for it. */
    Object english() {
        return readEnglish().language;
    }

    /** The same as rows, for who looks for a text by what it says. That is every key in English. */
    public static Map<?, ?> englishRows() {
        LanguageFiles files = last;
        Map<?, ?> rows = files == null ? null : files.readEnglish().rows;
        return rows == null ? Collections.emptyMap() : rows;
    }

    /** The same rows if they are here already, and else null. */
    static Map<?, ?> englishIfHere() {
        LanguageFiles files = last;
        Read known = files == null ? null : files.english.get();
        return known == null ? null : known.rows;
    }

    /** Another object when English may say something else than before. */
    static Object whichEnglish() {
        LanguageFiles files = last;
        return files == null ? null : files.ofEnglish;
    }

    private synchronized Read readEnglish() {
        Read known = english.get();
        if (known == null) {
            Object[] arguments = this.arguments.clone();
            List<?> languages = (List<?>) arguments[1];
            // Older games name them by another type, and always have English first.
            arguments[1] = languages.get(0) instanceof String ? Collections.singletonList("en_us") : languages.subList(0, 1);
            if (arguments.length > 2) {
                arguments[2] = false;
            }
            known = read(arguments, true);
            english = new SoftReference<>(known);
            hadEnglish = true;
        }
        return known;
    }

    /** What the game has read its language from. */
    static Packs packs() throws ReflectiveOperationException {
        return new GamePacks(last.arguments[0]);
    }

    /**
     * Has English there before anybody wants it, once for each time the game has read its language. To ask for it now
     * and then also keeps it: Java lets go of what nobody has looked at for long, however much room there is.
     */
    static void ready() {
        LanguageFiles files = last;
        if (files != null && files.english.get() == null && !files.hadEnglish && ((List<?>) files.arguments[1]).size() > 1) {
            files.english();
        }
    }

    private static final class Read {
        final Object language;
        /** Null for another one than English. */
        final Map<?, ?> rows;

        Read(Object language, Map<?, ?> rows) {
            this.language = language;
            this.rows = rows;
        }
    }

    /** @param reading has the game read its language, for which it now gets {@code language} */
    static void give(Object language, Runnable reading) {
        done = language;
        try {
            reading.run();
        } finally {
            done = null;
        }
    }
}
