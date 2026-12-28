package gg.moru.mangchi.ui.game;

import gg.moru.mangchi.ui.Spots;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import sun.misc.Unsafe;

/**
 * Stands in for a font of the game while somebody wants to know what is on the screen. That one still does everything, and this
 * one says what is written and where.
 */
final class GameFont extends FontRenderer {
    /** What OpenGL does with a place, in columns, and what it cuts off. */
    private static final int MODEL_VIEW = 2982;
    private static final int PROJECTION = 2983;
    private static final int BOX = 3088;
    private static final FloatBuffer matrix = BufferUtils.createFloatBuffer(16);
    private static final IntBuffer box = BufferUtils.createIntBuffer(16);
    private static final float[] moved = new float[16];
    private static final float[] projection = new float[16];
    /** How high a line is. */
    private static final int LINE = 9;
    private static final Map<FontRenderer, GameFont> ALL = new IdentityHashMap<>();
    /** Gets every line; null while nobody wants it. What was made while the game drew keeps this font, and draws with it later too. */
    private static Spots spots;

    /** Not final, for nobody calls the constructor. */
    private FontRenderer font;

    private GameFont() {
        super(null, null, null, false);
    }

    static boolean isRead() {
        return spots != null;
    }

    /** @param spots gets what is drawn from here on; null for nobody */
    static void read(Spots spots) {
        GameFont.spots = spots;
        if (spots != null) {
            // The same for all of a frame, and OpenGL is slow to say it.
            ask(PROJECTION, projection);
        }
    }

    /** @return the one that stands in for it, which may be itself */
    static GameFont of(FontRenderer font) {
        return font instanceof GameFont ? (GameFont) font : ALL.computeIfAbsent(font, GameFont::like);
    }

    /**
     * One that has all that the other has. Java makes it without its constructor, which reads the letters once more: there are
     * mods that have put letters of their own there.
     */
    private static GameFont like(FontRenderer font) {
        try {
            Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
            unsafe.setAccessible(true);
            GameFont made = (GameFont) ((Unsafe) unsafe.get(null)).allocateInstance(GameFont.class);
            for (Field field : FontRenderer.class.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    field.set(made, field.get(font));
                }
            }
            made.font = font;
            return made;
        } catch (ReflectiveOperationException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    @Override
    public int drawString(String text, float x, float y, int color, boolean hasShadow) {
        int end = font.drawString(text, x, y, color, hasShadow);
        if (spots != null && text != null) {
            see(text, x, y, hasShadow ? end - 1 : end);
        }
        return end;
    }

    @Override
    public void drawSplitString(String text, int x, int y, int width, int color) {
        font.drawSplitString(text, x, y, width, color);
        if (spots != null) {
            for (String line : font.listFormattedStringToWidth(text, width)) {
                see(line, x, y, x + font.getStringWidth(line));
                y += LINE;
            }
        }
    }

    @Override
    public int getStringWidth(String text) {
        return font.getStringWidth(text);
    }

    @Override
    public int getCharWidth(char letter) {
        return font.getCharWidth(letter);
    }

    @Override
    public String trimStringToWidth(String text, int width) {
        return font.trimStringToWidth(text, width);
    }

    @Override
    public String trimStringToWidth(String text, int width, boolean isFromEnd) {
        return font.trimStringToWidth(text, width, isFromEnd);
    }

    @Override
    public int getWordWrappedHeight(String text, int width) {
        return font.getWordWrappedHeight(text, width);
    }

    @Override
    public List<String> listFormattedStringToWidth(String text, int width) {
        return font.listFormattedStringToWidth(text, width);
    }

    @Override
    public void setUnicodeFlag(boolean isUnicode) {
        font.setUnicodeFlag(isUnicode);
    }

    @Override
    public boolean getUnicodeFlag() {
        return font.getUnicodeFlag();
    }

    @Override
    public void setBidiFlag(boolean isMixed) {
        font.setBidiFlag(isMixed);
    }

    @Override
    public boolean getBidiFlag() {
        return font.getBidiFlag();
    }

    @Override
    public int getColorCode(char letter) {
        return font.getColorCode(letter);
    }

    /** Where that is in the window, wherever the game and mods have turned and moved it to. */
    private static void see(String text, float x, float y, float right) {
        try {
            Minecraft game = Minecraft.getMinecraft();
            ask(MODEL_VIEW, moved);
            float fromX = Float.MAX_VALUE;
            float fromY = Float.MAX_VALUE;
            float toX = -Float.MAX_VALUE;
            float toY = -Float.MAX_VALUE;
            for (int i = 0; i < 4; i++) {
                float[] place = by(projection, by(moved, new float[] {(i & 1) == 0 ? x : right, (i & 2) == 0 ? y : y + LINE, 0, 1}));
                float across = (place[0] / place[3] + 1) / 2 * game.displayWidth;
                float down = (1 - place[1] / place[3]) / 2 * game.displayHeight;
                fromX = Math.min(fromX, across);
                fromY = Math.min(fromY, down);
                toX = Math.max(toX, across);
                toY = Math.max(toY, down);
            }
            spots.add(spots.seen(text), fromX, fromY, toX, toY, cut(game.displayHeight), spots.tooltip());
        } catch (RuntimeException | LinkageError problem) {
            spots.failed(problem);
            spots = null;
        }
    }

    private static void ask(int what, float[] answer) {
        matrix.clear();
        GL11.glGetFloat(what, matrix);
        matrix.get(answer);
    }

    private static float[] by(float[] matrix, float[] place) {
        float[] to = new float[4];
        for (int i = 0; i < 16; i++) {
            to[i % 4] += matrix[i] * place[i / 4];
        }
        return to;
    }

    /** @return left, top, right and bottom of what is left, in the window's pixels; null for all of it */
    private static float[] cut(int down) {
        if (!GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)) {
            return null;
        }
        box.clear();
        GL11.glGetInteger(BOX, box);
        return new float[] {box.get(0), down - box.get(1) - box.get(3), box.get(0) + box.get(2), down - box.get(1)};
    }
}
