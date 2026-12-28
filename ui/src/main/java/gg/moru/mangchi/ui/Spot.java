package gg.moru.mangchi.ui;

/** A line of text that the game's screen has drawn in this frame, and where. Places are pixels of the window. */
public final class Spot {
    /** As it is seen, without its colors. */
    public final String text;
    public final float left;
    public final float top;
    public final float right;
    public final float bottom;
    /** The same number for all lines of a tooltip, and 0 for what is in none. */
    public final int tooltip;

    public Spot(String text, float left, float top, float right, float bottom, int tooltip) {
        this.text = text;
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
        this.tooltip = tooltip;
    }
}
