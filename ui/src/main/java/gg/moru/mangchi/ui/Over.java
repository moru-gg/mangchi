package gg.moru.mangchi.ui;

import java.util.function.UnaryOperator;

/**
 * Lies over the screen of the game, until it is closed or the game shows another one. That goes on as if nothing were there: a
 * chest stays open, and the world does not wait. It gets neither the mouse nor the keys, and one knows what it writes, see
 * {@link Canvas#spots}. In the world there is no screen, and this becomes one, so that the player stands still.
 */
public interface Over extends View {
    /** @param shown what the game makes of a string right before it draws it */
    void openOver(UnaryOperator<String> shown);

    /** The game begins to draw the screen below. */
    void drawing();

    /** A tooltip of that begins, or ends. */
    void tip(boolean isBeginning);

    /** All of a frame is drawn, and this comes over it. */
    void drawn(Object graphics);

    /** A button of the mouse goes down or up. */
    void mouse(int button, boolean isDown);
}
