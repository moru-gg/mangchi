package gg.moru.mangchi.ui;

/** A picture that has been read. */
public final class Pixels {
    final int width;
    final int height;
    /** ARGB, line by line. */
    final int[] colors;

    public Pixels(int width, int height, int[] colors) {
        this.width = width;
        this.height = height;
        this.colors = colors;
    }
}
