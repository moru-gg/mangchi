package gg.moru.mangchi.ui;

/** What the game has drawn, without our button. Lengths are the game's own pixels. */
public interface Sight {
    /** @return that place in the window's pixels, from whichever side; null when nobody can tell */
    Pixels at(int x, int y, int width, int height);
}
