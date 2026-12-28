package gg.moru.mangchi.font;

import gg.moru.mangchi.core.FontReader;
import gg.moru.mangchi.core.GameFont;

/** How the game comes to its letters, which it does in another way since 1.13. */
interface Way {
    /** The letters of one font, in the form that the game has its own in. */
    interface Letters {
        /** Only on the game's thread. */
        void close();
    }

    /** The game can't read a font. */
    final class Refused extends Exception {
        private static final long serialVersionUID = 1;

        Refused(Throwable cause) {
            super("the game can't read it", cause);
        }
    }

    /** How many pixels of the screen one of the game's takes. */
    int scale(Object game) throws ReflectiveOperationException;

    /** What reads the file. */
    FontReader reader(Object game) throws ReflectiveOperationException;

    /** Not on the game's thread. */
    Letters read(GameFont font, Object game) throws ReflectiveOperationException, Refused;

    /**
     * Puts letters before the game's own. Only on its thread.
     *
     * @param before those that are there now, which go; null for none
     * @param letters null for the game's own alone
     */
    void show(Letters before, Letters letters, Object game) throws ReflectiveOperationException;
}
