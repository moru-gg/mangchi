package gg.moru.mangchi.screen;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.modpack.BookPages;
import gg.moru.mangchi.picture.GameTextures;
import gg.moru.mangchi.text.Drawn;
import gg.moru.mangchi.text.GameLanguage;
import gg.moru.mangchi.text.Original;
import java.util.Map;

/** A key that is down. When that goes on for longer than a press takes, everything is shown in English. */
final class Press {
    private static final long SHORT = 220;

    private final Log log;
    private final long began = System.nanoTime();
    /** Only on the game's thread, as is all of this but the preparing. */
    private boolean isOver;
    boolean isShown;

    /** @param isLong whether nobody has to wait to see what kind of a press it is */
    Press(boolean isLong, Log log) {
        this.log = log;
        Thread waiting = new Thread(() -> prepare(isLong), "mangchi original");
        waiting.setDaemon(true);
        waiting.start();
    }

    private void prepare(boolean isLong) {
        try {
            GameTextures.prepareOriginals();
            Object english = Original.prepare();
            Map<String, String> pages = BookPages.english();
            if (!isLong) {
                Thread.sleep(Math.max(0, SHORT - time()));
            }
            GameLanguage.run(() -> {
                if (!isOver) {
                    isShown = true;
                    Original.show(english, log);
                    Drawn.showOriginals(pages);
                    GameTextures.showOriginals(true);
                }
            });
        } catch (InterruptedException ended) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException problem) {
            log.warn("cannot show the original", problem);
        }
    }

    private long time() {
        return (System.nanoTime() - began) / 1_000_000;
    }

    /**
     * @return whether it was a short one, which has shown nothing. Its time doesn't tell: the game hears of both ends of
     *     a press between two frames, and one frame can take longer than any press
     */
    boolean end() {
        isOver = true;
        Original.hide(log);
        Drawn.showOriginals(null);
        GameTextures.showOriginals(false);
        return !isShown;
    }
}
