package gg.moru.mangchi.ui.game;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

/** Rectangles out of our picture, as one of the things that a frame is put together from. */
abstract class GameQuads implements GuiElementRenderState {
    private final TextureSetup picture;
    private final float[] places;
    private final int[] colors;
    private final float pixel;
    private final ScreenRectangle bounds;

    /**
     * @param places and {@code colors}: as {@link gg.moru.mangchi.ui.Canvas#paint} has them, and nobody else's any more
     * @param pixel how much of the game's own one of the window is
     */
    GameQuads(TextureSetup picture, float[] places, int[] colors, float pixel) {
        this.picture = picture;
        this.places = places;
        this.colors = colors;
        this.pixel = pixel;
        float left = Float.MAX_VALUE;
        float top = Float.MAX_VALUE;
        float right = 0;
        float bottom = 0;
        for (int at = 0; at < places.length; at += 8) {
            left = Math.min(left, places[at]);
            top = Math.min(top, places[at + 1]);
            right = Math.max(right, places[at + 2]);
            bottom = Math.max(bottom, places[at + 3]);
        }
        int x = (int) (left * pixel);
        int y = (int) (top * pixel);
        bounds = new ScreenRectangle(x, y, (int) Math.ceil(right * pixel) - x, (int) Math.ceil(bottom * pixel) - y);
    }

    @Override
    public void buildVertices(VertexConsumer vertices) {
        for (int i = 0; i < colors.length; i++) {
            corner(vertices, i, 0, 1);
            corner(vertices, i, 0, 3);
            corner(vertices, i, 2, 3);
            corner(vertices, i, 2, 1);
        }
    }

    private void corner(VertexConsumer vertices, int i, int across, int down) {
        int at = 8 * i;
        vertices.addVertex(places[at + across] * pixel, places[at + down] * pixel, 0)
                .setUv(places[at + 4 + across], places[at + 4 + down])
                .setColor(colors[i]);
    }

    @Override
    public TextureSetup textureSetup() {
        return picture;
    }

    /** The painter has cut everything itself. */
    @Override
    public ScreenRectangle scissorArea() {
        return null;
    }

    /** By these the game knows what lies above what. */
    @Override
    public ScreenRectangle bounds() {
        return bounds;
    }
}
