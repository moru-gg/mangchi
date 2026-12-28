package gg.moru.mangchi.ui.game;

import gg.moru.mangchi.ui.Pixels;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/** What this frame has until now. Before 26.1 the game draws a thing as soon as it is told to. */
final class Frame {
    private Frame() {}

    /**
     * @param scale how many of the window's pixels are one of the game's own, which all the others are in
     * @param down the height of the window, in its pixels
     * @return from the bottom up
     */
    static Pixels at(int x, int y, int width, int height, int scale, int down) {
        int across = width * scale;
        int lines = height * scale;
        IntBuffer colors = ByteBuffer.allocateDirect(4 * across * lines).order(ByteOrder.nativeOrder()).asIntBuffer();
        // As they are at first. A mod may have left another one, and then it would write beyond the end.
        GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
        GL11.glReadPixels(x * scale, down - (y + height) * scale, across, lines, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, colors);
        int[] all = new int[across * lines];
        colors.get(all);
        return new Pixels(across, lines, all);
    }
}
