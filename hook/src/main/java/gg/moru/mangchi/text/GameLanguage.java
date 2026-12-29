package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Log;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/** The game's own languages: tells which is on, and has the game read them again. */
public final class GameLanguage {
    /** Until 1.12 with another ending. */
    private static final String OWN_FILE = "/assets/minecraft/lang/en_us";
    private static final List<UnaryOperator<Map<?, ?>>> WHEN_READ = new CopyOnWriteArrayList<>();
    private static final List<Runnable> WHEN_USED = new CopyOnWriteArrayList<>();
    /** All of ours that any language had. */
    private static final Set<String> KEYS = ConcurrentHashMap.newKeySet();
    /** For what takes longer than a frame, one after the other. */
    private static final Executor BESIDE = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "mangchi languages");
        thread.setDaemon(true);
        return thread;
    });
    /** How often somebody wanted the languages read again. */
    private static final AtomicInteger TIMES = new AtomicInteger();
    private static volatile Log log;
    private static volatile Executor game;
    private static volatile Runnable reading;
    private static volatile Object on;
    private static volatile boolean hasCode = true;
    private static volatile boolean hasFiles = true;

    private GameLanguage() {}

    static void start(Log log) {
        GameLanguage.log = log;
    }

    /**
     * Reads the language files again and shows what is in them, as F3+T does, and nothing else it does. The game
     * goes on while they are read.
     */
    public static void readAgain() {
        int time = TIMES.incrementAndGet();
        beside(() -> {
            LanguageFiles files = LanguageFiles.last();
            // Whoever has asked after this one gets what this one would.
            if (files == null || time != TIMES.get()) {
                return;
            }
            try {
                Object language = files.load();
                run(() -> {
                    // The game may have read them itself by now, or others than these, and what comes next is newer.
                    if (files == LanguageFiles.last() && time == TIMES.get()) {
                        Original.replace(() -> LanguageFiles.give(language, reading), log);
                    }
                });
            } catch (RuntimeException problem) {
                log.warn("could not read the languages again", problem);
            }
        });
    }

    /** Runs what takes longer than a frame while the game goes on, and after all that was given here before. */
    public static void beside(Runnable action) {
        BESIDE.execute(() -> {
            loadAsTheGame();
            action.run();
        });
    }

    /**
     * Has this thread load classes as the game's own does. Forge changes each class while it is loaded, and asks the
     * thread for the one it extends. A thread from before the game does not find that, and an event of the game or
     * of a mod that is loaded there never works.
     */
    public static void loadAsTheGame() {
        if (game != null) {
            Thread.currentThread().setContextClassLoader(game.getClass().getClassLoader());
        }
    }

    /** The game itself; null while there is none. */
    public static Object game() {
        return game;
    }

    /** The language file that is in the game's own jar; null while there is no game, or where nobody finds it. */
    public static InputStream ownFile() {
        Object game = GameLanguage.game;
        if (game == null) {
            return null;
        }
        InputStream file = game.getClass().getResourceAsStream(OWN_FILE + ".json");
        return file == null ? game.getClass().getResourceAsStream(OWN_FILE + ".lang") : file;
    }

    /** Runs something between two frames; not at all while there is no game yet. */
    public static void run(Runnable action) {
        if (game != null) {
            game.execute(action);
        }
    }

    static Log log() {
        return log;
    }

    /** The language that is on; the game's own object. */
    static Object on() {
        return on;
    }

    /** What the language that is on has for a key, and the key when that is nothing. */
    @SuppressWarnings("unchecked")
    public static String text(String key) {
        Object text = on == null ? null : ((Function<String, ?>) on).apply(key);
        return text instanceof String ? (String) text : key;
    }

    /** Whether texts are translated that are in the code of mods. Seen after {@link #useAgain}. */
    public static void showCode(boolean isOn) {
        hasCode = isOn;
    }

    /** Whether a text of the modpack is translated wherever a mod shows it. Seen after {@link #useAgain}. */
    public static void showFiles(boolean isOn) {
        hasFiles = isOn;
    }

    /** Has everything that shows something of ours look at it again. */
    public static void useAgain() {
        run(() -> {
            if (on != null) {
                use(on);
            }
        });
    }

    /** Whether a language with these rows was read to show our translations. */
    public static boolean isShown(Map<?, ?> rows) {
        return Language.isShown(rows);
    }

    /** For who knows more rows than the files have: gets those of each language that is read, and gives all. */
    public static void whenRead(UnaryOperator<Map<?, ?>> more) {
        WHEN_READ.add(more);
    }

    /** For who keeps what a text said: {@code forget} runs on the game's thread each time a language came on. */
    public static void whenUsed(Runnable forget) {
        WHEN_USED.add(forget);
    }

    // Called by the game's classes.

    /** The game is there; it runs what it is given between two frames. */
    public static void running(Object minecraft) {
        Drawn.here();
        game = (Executor) minecraft;
    }

    /** {@code languages.method(packs)} is about to read the game's language. */
    public static void reading(Object languages, Object packs, String method) {
        Original.forget();
        reading = () -> {
            try {
                for (Method found : languages.getClass().getMethods()) {
                    if (found.getName().equals(method) && found.getParameterCount() == 1
                            && found.getParameterTypes()[0].isInstance(packs)) {
                        found.invoke(languages, packs);
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException problem) {
                log.warn("could not read the languages again", problem);
            }
        };
    }

    /** A language was read, perhaps one of a mod for itself. @return the rows it gets */
    public static Map<?, ?> read(Map<?, ?> rows) {
        Map<?, ?> all = rows;
        for (UnaryOperator<Map<?, ?>> more : WHEN_READ) {
            all = more.apply(all);
        }
        know(all.keySet());
        return LanguageFiles.sharing(all);
    }

    /** Takes down which of these rows are ours. */
    static void know(Set<?> keys) {
        for (Object key : keys) {
            if (key instanceof String && ((String) key).startsWith("moru.")) {
                KEYS.add((String) key);
            }
        }
    }

    /**
     * This language is on from now.
     *
     * @param language the game's own, or one that a mod has put around it. It is asked itself for each row, and
     *     only here: other mods have code in there, which must not run each time a text is made or drawn.
     */
    @SuppressWarnings("unchecked")
    public static void use(Object language) {
        on = language;
        Map<String, String> rows = new HashMap<>();
        for (String key : KEYS) {
            Object text = ((Function<String, ?>) language).apply(key);
            if (text instanceof String && !text.equals(key)) {
                rows.put(key, (String) text);
            }
        }
        Drawn.use(new Language(rows, hasCode, hasFiles));
        if (game != null) {
            WHEN_USED.forEach(game::execute);
        }
    }
}
