package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.screen.Entrance;
import gg.moru.mangchi.text.GameLanguage;

/** Keys and presses, which the game until 1.12 takes one after the other wherever it wants them, and what it draws. */
public final class OldInput {
    private static final int PRESSED = 1;
    private static final long WINDOW = 0;
    private static volatile Supply translations;
    /** What the game shows as its title screen; Custom Main Menu has one of its own. */
    private static Object title;

    private OldInput() {}

    static void start(Supply translations) {
        OldInput.translations = translations;
    }

    /** @return {@code isThere}, whether the game got one more key */
    public static boolean key(boolean isThere, int key, boolean isDown) {
        // One without a number is a letter that somebody has put together out of several keys.
        if (isThere && key != 0) {
            Entrance.oldKey(GameLanguage.game(), Names.kind(), key, isDown);
        }
        return isThere;
    }

    /**
     * @param button less than 0 when the mouse has only moved, or its wheel
     * @return whether there is something of the mouse for the game; what is ours it does not get to see
     */
    public static boolean mouse(boolean isThere, int button, boolean isDown) {
        return isThere && (button < 0 || Entrance.mouse(WINDOW, button, isDown ? PRESSED : 0) == WINDOW);
    }

    /** The game was about to show {@code wanted}, and the mods have made {@code shown} of it. */
    public static void opens(Object wanted, Object shown) {
        if (wanted != null && Names.is("title", wanted.getClass().getName())) {
            title = shown;
        }
    }

    /** A screen is drawn, and with the first one the game has started. */
    public static void drawn(Object screen, int mouseX, int mouseY, float partial) {
        translations.gameIsUp();
        OldTyping.drawnAll(screen);
        Entrance.drawn(screen, title, Names.kind(), mouseX, mouseY, partial);
    }
}
