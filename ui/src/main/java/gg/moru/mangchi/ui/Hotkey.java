package gg.moru.mangchi.ui;

/** A key that somebody chooses here: the one for all of this, which the game itself remembers, or another. */
public interface Hotkey {
    /** In the place of a key's number: Shift and the space bar. GLFW's own end far below. */
    int SHIFT_SPACE = 1001;

    /** What it is called; null when there is none. */
    String name();

    /** What else the game does with it; null when that is nothing. */
    String other();

    /** Takes another one, as if somebody had chosen it in the game's controls. */
    void change(int key);

    /**
     * Somebody has pressed one, to have it from now on.
     *
     * @return false when it can't be that one, and the next may be it
     */
    default boolean take(int key, boolean isShifted) {
        if (key > 0) {
            change(key);
        }
        return true;
    }
}
