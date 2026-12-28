package gg.moru.mangchi.typing;

/** Types in the place of the player, by the same way his own keys go: through every mod that listens to them. */
public interface Hands {
    void type(char letter) throws ReflectiveOperationException;

    /** Presses Backspace once. */
    void back() throws ReflectiveOperationException;

    /** What the game shows now, and null in the world. */
    Object screen() throws ReflectiveOperationException;

    /** What is written where it shows a page, which only ever goes on at its end; null where it shows anything else. */
    default String page() throws ReflectiveOperationException {
        return null;
    }

    /** Who there seems to wait for letters, apart from the fields that we know: the screen, or something on it. Null for nobody. */
    default Object waiting() throws ReflectiveOperationException {
        return Unknown.on(screen());
    }
}
