package gg.moru.mangchi.typing;

import gg.moru.mangchi.ui.Hotkey;

/**
 * The key between Korean and English. On most Korean keyboards it is the right Alt, whatever is printed on it. On some it
 * is a key of its own, which GLFW has no name for. Those two always do it, and one more that the player may choose.
 */
public final class SwitchKey {
    /** For the key that is only for this. GLFW's own numbers end far below. */
    public static final int HANGUL = 1000;
    private static final int RIGHT_ALT = 346;
    private static final int SPACE = 32;
    private static final int UNNAMED = -1;

    private int chosen;
    /** Whether the space of Shift and Space is still to come. */
    private boolean isSpaceComing;

    /** @param key 0 for none */
    void choose(int key) {
        chosen = key;
    }

    boolean is(int key, boolean isShifted) {
        boolean isSpace = chosen == Hotkey.SHIFT_SPACE && key == SPACE && isShifted;
        isSpaceComing = isSpace;
        return isSpace || key == HANGUL || key == RIGHT_ALT || key == chosen && key != 0;
    }

    /** Whether it was the space bar, which writes nothing this time. */
    boolean isSpace() {
        return isSpaceComing;
    }

    boolean isEaten(int character) {
        boolean isEaten = isSpaceComing && character == ' ';
        isSpaceComing = false;
        return isEaten;
    }

    /** The key GLFW has no name for, by its place on the keyboard. That is another number on each system. */
    public static int named(int key, int scan) {
        if (key != UNNAMED) {
            return key;
        }
        String system = System.getProperty("os.name");
        boolean isIt = system.startsWith("Windows") ? (scan & 0xFF) == 0x72 || (scan & 0xFF) == 0xF2
                : system.startsWith("Mac") ? scan == 0x68
                // Counted from 8 under X11, and from 0 under Wayland.
                : scan == 130 || scan == 122;
        return isIt ? HANGUL : key;
    }
}
