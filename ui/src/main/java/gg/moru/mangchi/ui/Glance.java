package gg.moru.mangchi.ui;

/** What comes by itself, lies over a corner of the game for a while, and takes nothing from it. */
public interface Glance {
    /** To be called last in every frame. */
    void draw(Object graphics) throws Exception;

    /** @return whether the mouse was pressed on it; the game should not hear of that */
    boolean press();
}
