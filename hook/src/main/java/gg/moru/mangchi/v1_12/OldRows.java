package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.text.Asked;
import gg.moru.mangchi.text.Edited;
import gg.moru.mangchi.text.GameLanguage;
import gg.moru.mangchi.text.LanguageFiles;
import gg.moru.mangchi.text.Rows;
import gg.moru.mangchi.text.Written;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A language of the game until 1.12. Its rows are in two places: what the game draws asks one of them, and what it has
 * as a message asks the other. Mods put rows of their own into both, which no file has.
 */
public final class OldRows implements Rows {
    private static final MethodHandle READ;
    /** A colour, or what stands before the next one. */
    private static final Pattern PART = Pattern.compile("(\u00a7.)|[^\u00a7\n]+");
    /** How many there are of a thing, before its name. */
    private static final Pattern COUNT = Pattern.compile("\\d+ ");
    private static volatile Log log;

    // All of this only on the game's thread.
    /** Where the rows are that are drawn. */
    private static Object place;
    /** The language the game has read, whichever is shown now. */
    private static OldRows read;
    /** The language that is shown now. */
    private static OldRows shown;
    /** By what a row of {@link #read} says its key; null until somebody asks. */
    private static Map<String, String> keys;
    /** Where those of the messages are, and in what. */
    private static Object messages;
    private static Field all;
    /** What mods had put in when we had the game read its files again. */
    private static Map<String, String> moreDrawn = Collections.emptyMap();
    private static Map<String, String> moreSaid = Collections.emptyMap();

    private final Map<String, String> rows;
    private final boolean isUnicode;
    private final List<?> languages;
    /** The rows as they are in the two places, below what the player has changed by hand. */
    private Map<String, String> drawn;
    private Map<String, String> said;

    static {
        try {
            READ = MethodHandles.lookup()
                    .findStatic(OldRows.class, "read", MethodType.methodType(OldRows.class, Object.class, List.class))
                    .asSpreader(Object[].class, 2).asType(MethodType.methodType(Object.class, Object[].class));
        } catch (ReflectiveOperationException impossible) {
            throw new ExceptionInInitializerError(impossible);
        }
    }

    private OldRows(Map<String, String> rows, List<?> languages, boolean isUnicode) {
        this.rows = rows;
        this.languages = languages;
        this.isUnicode = isUnicode;
    }

    static void start(Log log) {
        OldRows.log = log;
    }

    /** By the game's own code, which also knows what Forge has added to it. */
    @SuppressWarnings("unchecked")
    private static OldRows read(Object packs, List<?> languages) throws ReflectiveOperationException {
        Class<?> type = Names.type("rows", packs);
        Object fresh = type.getConstructor().newInstance();
        Members.method(type, "rows.read").invoke(fresh, packs, languages);
        Map<?, ?> all = GameLanguage.read((Map<?, ?>) Members.field(type, "rows.all").get(fresh));
        return new OldRows((Map<String, String>) all, languages, Members.field(type, "rows.unicode").getBoolean(fresh));
    }

    // Called by the game's classes, one right after the other.

    /** Reads the languages into {@code place}. */
    public static void load(Object place, Object packs, List<?> languages) throws Throwable {
        try {
            OldRows before = read;
            // Only the files are read again. What mods have added stays, as it would not if the game had begun this.
            boolean staysElse = before != null && before.said != null && LanguageFiles.isGiven();
            moreDrawn = staysElse ? before.added(before.drawn) : Collections.emptyMap();
            moreSaid = staysElse ? before.added(before.said) : Collections.emptyMap();
            OldRows now = (OldRows) LanguageFiles.load(READ, new Object[] {packs, languages});
            now.drawn = new HashMap<>(Edited.under(now.rows));
            now.drawn.putAll(moreDrawn);
            now.said = before == null ? null : before.said;
            OldRows.place = place;
            read = now;
            keys = null;
            now.show(now.edited(now.drawn));
        } catch (ReflectiveOperationException | RuntimeException problem) {
            read = null;
            log.warn("the game reads its languages without us", problem);
            try {
                Members.method(place.getClass(), "rows.read").invoke(place, packs, languages);
            } catch (InvocationTargetException itsOwn) {
                throw itsOwn.getCause();
            }
        }
    }

    /** Gives the rows that are drawn to the messages too. */
    @SuppressWarnings("unchecked")
    public static synchronized void tell(Map<String, String> rows) {
        try {
            Class<?> type = Names.type("server-rows", place);
            messages = Members.field(type, "server-rows.only").get(null);
            all = Members.field(type, "server-rows.all");
            OldRows now = read;
            if (now != null && now.said != null) {
                // Those of another language may be there, for as long as a key is held.
                all.set(messages, now.said);
            }
            Members.method(type, "server-rows.set").invoke(null, Edited.under(rows));
            if (now != null) {
                now.said = (Map<String, String>) all.get(messages);
                now.said.putAll(moreSaid);
                all.set(messages, now.edited(now.said));
                shown = now;
                GameLanguage.use(now);
            }
        } catch (ReflectiveOperationException | RuntimeException problem) {
            log.warn("messages stay in the language they are in", problem);
        }
    }

    /** Called by CraftTweaker: a script has given something a name, which the game has as a message now. */
    @SuppressWarnings("unchecked")
    public static synchronized void named(String key, String name) throws IllegalAccessException {
        if (messages != null) {
            ((Map<String, String>) all.get(messages)).put(key, Written.shown(name));
        }
    }

    @Override
    public String apply(String key) {
        String text = rows.get(key);
        return text == null ? key : text;
    }

    /** Whether the language of the modpack is shown in place of the one that was read. */
    static boolean isOriginal() {
        return shown != read;
    }

    /** Whether nobody has asked for another language than that. */
    static boolean isEnglish() {
        return shown == null || shown.languages.equals(Collections.singletonList("en_us"));
    }

    /** What a row that says {@code text} says in the language that is shown now; the same when none does. */
    static synchronized String now(String text) {
        if (keys == null) {
            Map<String, String> all = new HashMap<>(read.rows.size() * 2);
            // Of several that say the same rather the game's own, which are the short ones.
            read.rows.forEach((key, row) -> all.merge(row, key, (one, other) -> one.length() <= other.length() ? one : other));
            keys = all;
        }
        String key = keys.get(text);
        return key == null ? text : shown.rows.getOrDefault(key, text);
    }

    /** The same for a text that was put together: for each part of it between line breaks and colours. */
    static String parts(String text) {
        Matcher part = PART.matcher(text);
        StringBuffer all = new StringBuffer();
        while (part.find()) {
            Matcher count = COUNT.matcher(part.group());
            int name = count.lookingAt() ? count.end() : 0;
            String now = part.group(1) != null ? part.group() : part.group().substring(0, name) + now(part.group().substring(name));
            part.appendReplacement(all, Matcher.quoteReplacement(now));
        }
        return part.appendTail(all).toString();
    }

    /** What stands in one of the two places and is not from us. */
    private Map<String, String> added(Map<String, String> now) {
        Map<String, String> added = new HashMap<>();
        for (Map.Entry<String, String> row : now.entrySet()) {
            // Those we have put there are the same strings.
            if (Edited.under(rows).get(row.getKey()) != row.getValue()) {
                added.put(row.getKey(), row.getValue());
            }
        }
        return added;
    }

    private Map<String, String> edited(Map<String, String> rows) {
        return Edited.over(rows, Edited.own(this.rows));
    }

    @Override
    public Map<String, String> rows() {
        return rows;
    }

    @Override
    public Rows with(Map<String, String> rows) {
        OldRows same = new OldRows(rows, languages, isUnicode);
        same.drawn = drawn;
        same.said = said;
        return same;
    }

    @Override
    public void use() throws ReflectiveOperationException {
        synchronized (OldRows.class) {
            if (drawn != null && drawn == read.drawn) {
                // The one that was read, but for what the player has changed since.
                read = this;
                keys = null;
            }
            Map<String, String> drawn = edited(this.drawn);
            Map<String, String> said = edited(this.said);
            if (this != read) {
                drawn = new HashMap<>(rows);
                drawn.putAll(read.added(read.drawn));
                drawn.putAll(read.added(read.said));
                said = drawn;
            }
            show(drawn);
            all.set(messages, said);
            lookAgain();
            shown = this;
            GameLanguage.use(this);
        }
    }

    /** Has every message make anew what it says. */
    private static void lookAgain() throws ReflectiveOperationException {
        Field time = Members.field(messages.getClass(), "server-rows.time");
        time.setLong(messages, Math.max(System.currentTimeMillis(), time.getLong(messages) + 1));
    }

    @Override
    @SuppressWarnings("unchecked")
    public Runnable through(UnaryOperator<Map<String, String>> others) throws ReflectiveOperationException {
        synchronized (OldRows.class) {
            Field drawn = Members.field(place.getClass(), "rows.all");
            Runnable first = Asked.exchange(drawn, place, others.apply((Map<String, String>) drawn.get(place)));
            Runnable second = Asked.exchange(all, messages, others.apply((Map<String, String>) all.get(messages)));
            lookAgain();
            return () -> {
                synchronized (OldRows.class) {
                    first.run();
                    second.run();
                }
            };
        }
    }

    /** What {@code ask} says while messages are in this language. Nothing is drawn meanwhile. */
    <T> T during(Callable<T> ask) throws Exception {
        synchronized (OldRows.class) {
            Object now = all.get(messages);
            all.set(messages, rows);
            try {
                return ask.call();
            } finally {
                all.set(messages, now);
            }
        }
    }

    /** The place gets other rows, and the game the letters it has for them. */
    private void show(Map<String, String> drawn) throws ReflectiveOperationException {
        Members.field(place.getClass(), "rows.all").set(place, drawn);
        Members.field(place.getClass(), "rows.unicode").setBoolean(place, isUnicode);
        Object game = GameLanguage.game();
        Object font = game == null ? null : Members.field(game.getClass(), "game.font").get(game);
        if (font != null) {
            Members.method(Names.type("old-font", game), "old-font.unicode").invoke(font, Members.method(game.getClass(), "game.unicode").invoke(game));
        }
    }
}
