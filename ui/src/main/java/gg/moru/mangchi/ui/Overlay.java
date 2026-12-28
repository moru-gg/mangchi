package gg.moru.mangchi.ui;

/** What is shown over the game and gets the mouse and the keys while it is. Places are pixels of the window. */
public interface Overlay {
    void frame(Canvas canvas, float mouseX, float mouseY);

    void pressed(float x, float y, int button);

    void released(float x, float y, int button);

    /** @param lines how far the wheel was turned; up is more than 0 */
    default void scrolled(float x, float y, float lines) {}

    /** @return whether it did something with the key; the game does nothing with it then */
    default boolean key(int key, boolean control, boolean shift, boolean alt) {
        return false;
    }

    default void typed(int codePoint) {}

    /** @param text what an input method has so far and may still change, such as a syllable of Korean; or nothing */
    default void composing(String text) {}

    /** What the game has around it cannot be drawn. */
    default void failed(Throwable problem) {}

    /** The game has taken it away. */
    void closed();
}
