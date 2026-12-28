package gg.moru.mangchi.ui;

/** The game's side of an {@link Overlay}: a screen of the game, or only something that lies over whatever there is. */
public interface View {
    /** Becomes the screen of the game, until it is closed. */
    void open();

    /** Draws a frame without being that. */
    void draw(Object graphics);

    /** Gives back what drawing took. A screen does that by itself. */
    void end();
}
