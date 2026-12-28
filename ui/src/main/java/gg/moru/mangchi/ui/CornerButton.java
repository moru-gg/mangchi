package gg.moru.mangchi.ui;

/** The way to our screens on the game's title screen and in its pause menu. Lengths are the game's own pixels. */
public interface CornerButton {
    /** Called when a screen of the game and everything that others lay over it is drawn. */
    void draw(Object screen, Object graphics, int mouseX, int mouseY, float partial);

    /**
     * Called before the game's screen hears of the mouse being pressed.
     *
     * @return whether it was for the button
     */
    boolean press();
}
