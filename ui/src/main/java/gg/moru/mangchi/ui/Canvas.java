package gg.moru.mangchi.ui;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

/**
 * What the screens need of a game. There is one of these for each way the game draws, and nothing else in
 * here knows which version it is. All lengths are pixels of the window, whatever size the player has set for
 * the game's interface.
 */
public interface Canvas {
    /** How wide and how high the picture is that {@link #paint} takes everything from. */
    int SHEET = 1024;

    /** Where the player is: in the world with nothing before it, in the pause menu, or anywhere else. */
    enum Place { WORLD, PAUSE, ELSEWHERE }

    Place place();

    int pixelsAcross();

    int pixelsDown();

    /** How many pixels the game makes of one of its own. */
    float gameScale();

    /**
     * New pixels for the picture.
     *
     * @param colors ARGB, line by line, of all of it
     */
    void refresh(int[] colors, int left, int top, int right, int bottom);

    /**
     * Rectangles out of the picture, the later ones above the earlier.
     *
     * @param places eight for each: left, top, right and bottom in the window, then in the picture, from 0 to 1
     * @param colors ARGB, one for each, which the picture's own are multiplied with
     */
    void paint(float[] places, int[] colors, int count);

    /** The same in one color, for shadows: until 1.21 the game leaves out what {@link #paint} has fainter than a tenth. */
    void shade(float[] places, int color, int count);

    /** How wide a line is in the game's own font, in the game's pixels. For letters that ours does not have. */
    float gameTextWidth(String line);

    /** A line in the game's own font, above everything until now, and cut at the four edges. */
    void gameText(
            String line, float x, float y, float scale, int color, int left, int top, int right, int bottom);

    /** Where somebody writes, for an input method that shows what there is to choose from. */
    default void writing(float left, float top, float right, float bottom) {}

    /**
     * What the screen below has written in this frame, the uppermost last. The same list until the next frame. Nothing where
     * this does not lie {@link Over} one.
     */
    default List<Spot> spots() {
        return Collections.emptyList();
    }

    /** Whether the mouse stays for the screen below where it was as that was drawn last, so that a tooltip does not go away. */
    default void hold(boolean isHeld) {}

    /** What somebody has copied last, here or elsewhere; nothing when that is no text. */
    default String clipboard() {
        return "";
    }

    default void clipboard(String text) {}

    /** Reads a PNG or JPEG file. On any thread. */
    Pixels read(byte[] file) throws IOException;

    /** Takes the overlay away. Nothing can be drawn from then on, also not in the same frame. */
    void close();

    /** Goes to where the player chooses the game's language, in the place of the overlay. */
    void chooseLanguage();
}
