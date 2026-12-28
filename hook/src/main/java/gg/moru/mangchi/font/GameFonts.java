package gg.moru.mangchi.font;

import gg.moru.mangchi.core.Fonts;
import gg.moru.mangchi.core.GameFont;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.font.Way.Letters;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.text.GameLanguage;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Has the game write in a font of the player's: it is read beside the game, and takes the place of the game's own between two frames. */
public final class GameFonts {
    /** In milliseconds. */
    private static final long LOOK = 500;

    /** Null where the game can't have another font. */
    private static volatile GameFonts on;

    private final Fonts fonts;
    private final Way way;
    private final Log log;
    /** Its thread is there as soon as somebody has chosen a font. A slow disk has many of them to look through, and nobody else waits for that. */
    private final ScheduledExecutorService beside = Executors.newSingleThreadScheduledExecutor(work -> {
        Thread thread = new Thread(work, "mangchi letters");
        thread.setDaemon(true);
        return thread;
    });
    /** How often somebody wanted a font read. */
    private final AtomicInteger times = new AtomicInteger();
    /** The scale of the interface that the letters were last read for. Only on that thread. */
    private int scale;
    private volatile boolean isBroken;
    /** The game reads its packs. When it has, it lets go of the fonts it has now. */
    private volatile boolean isReading;

    // Only on the game's thread.

    /** Null while the game writes in its own font. */
    private Letters shown;
    /** For the fonts that it has when it has read its packs. */
    private Letters next;
    /** Looks whether the scale is still the same; null when there is nothing to look after. */
    private Future<?> looking;

    private GameFonts(Fonts fonts, Way way, Log log) {
        this.fonts = fonts;
        this.way = way;
        this.log = log;
    }

    /** Nothing more is done until somebody chooses a font. */
    public static void start(Supply translations) {
        if (translations.getFonts() != null) {
            start(translations.getFonts(), translations.getLog());
        }
    }

    static void start(Fonts fonts, Log log) {
        GameFonts game = new GameFonts(fonts, Names.get("fonts") == null ? new Pages(log) : new Providers(log), log);
        on = game;
        fonts.whenChanged(game::load);
    }

    /** Called when the game begins to read all its packs. That takes longer than to read our font. */
    public static void reading() {
        GameFonts game = on;
        if (game != null && game.fonts.getChoice() != null) {
            game.isReading = true;
            game.load();
        }
    }

    /** Called when it has read them. */
    public static void read() {
        GameFonts game = on;
        if (game != null && game.isReading) {
            GameLanguage.run(game::showNext);
        }
    }

    private void showNext() {
        Letters ready = next;
        isReading = false;
        next = null;
        close(shown);
        shown = null;
        if (ready != null) {
            show(ready);
        }
    }

    /**
     * Called when a game until 1.12 begins to read all its packs. It does nothing else until it has read them, and then it has its own
     * letters again.
     */
    public static void readingAtOnce() {
        GameFonts game = on;
        if (game != null && game.fonts.getChoice() != null) {
            // What another thread asks for waits until then.
            game.beside.execute(() -> GameLanguage.run(game::showAgain));
        }
    }

    private void showAgain() {
        if (shown != null) {
            show(shown);
        }
        load();
    }

    /** Reads the font that is wanted now, and shows it. */
    private void load() {
        int time = times.incrementAndGet();
        beside.execute(() -> {
            // Whoever has asked after this one gets what this one would.
            if (time != times.get() || isBroken) {
                return;
            }
            GameLanguage.loadAsTheGame();
            try {
                Object game = GameLanguage.game();
                scale = scale(game);
                GameFont font = fonts.load(scale, way.reader(game));
                Letters letters = font == null ? null : read(font, game);
                GameLanguage.run(() -> {
                    if (time != times.get()) {
                        close(letters);
                    } else if (isReading) {
                        close(next);
                        next = letters;
                    } else {
                        show(letters);
                    }
                });
            } catch (ReflectiveOperationException | RuntimeException | LinkageError problem) {
                stop(problem);
            }
        });
    }

    private Letters read(GameFont font, Object game) throws ReflectiveOperationException {
        try {
            return way.read(font, game);
        } catch (Way.Refused problem) {
            fonts.miss(problem);
            return null;
        }
    }

    private int scale(Object game) throws ReflectiveOperationException {
        return Math.max(1, way.scale(game));
    }

    /** @param letters null for the game's own alone */
    private void show(Letters letters) {
        Letters before = shown;
        if (letters == null && before == null) {
            return;
        }
        try {
            way.show(before, letters, GameLanguage.game());
            shown = letters;
            if (letters != before) {
                close(before);
            }
            if (looking != null) {
                looking.cancel(false);
            }
            looking = letters == null ? null : beside.scheduleWithFixedDelay(this::look, LOOK, LOOK, TimeUnit.MILLISECONDS);
        } catch (ReflectiveOperationException | RuntimeException problem) {
            stop(problem);
        }
    }

    private static void close(Letters letters) {
        if (letters != null) {
            letters.close();
        }
    }

    /** Letters are read for one scale of the interface, pixel for pixel, and look rough in any other. */
    private void look() {
        try {
            if (!isBroken && scale != scale(GameLanguage.game())) {
                load();
            }
        } catch (ReflectiveOperationException | RuntimeException problem) {
            stop(problem);
        }
    }

    private void stop(Throwable problem) {
        isBroken = true;
        log.warn("the game keeps its own font", problem);
    }
}
