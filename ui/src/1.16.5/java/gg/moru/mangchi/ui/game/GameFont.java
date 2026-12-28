package gg.moru.mangchi.ui.game;

import com.mojang.blaze3d.platform.Window;
import com.mojang.math.Matrix4f;
import com.mojang.math.Vector4f;
import gg.moru.mangchi.ui.Spots;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.opengl.GL11;

/**
 * Stands in for a font of the game while somebody wants to know what is on the screen. That one still draws, and this one says
 * what and where. Whatever else the game and mods ask of a font it can do by itself, for it has the same letters.
 */
final class GameFont extends Font {
    /** What OpenGL does with a place, in columns: the game has nothing of its own for that yet. */
    private static final int MODEL_VIEW = 2982;
    private static final int PROJECTION = 2983;
    private static final float[] moved = new float[16];
    private static final float[] projection = new float[16];
    /** How high a line is. */
    private static final int LINE = 9;
    private static final Map<Font, GameFont> ALL = new IdentityHashMap<>();
    /** Gets every line; null while nobody wants it. What was made while the game drew keeps this font, and draws with it later too. */
    private static Spots spots;

    private final Font font;
    private final Vector4f corner = new Vector4f();

    private GameFont(Font font) {
        super((Function<?, ?>) of(font, Function.class));
        this.font = font;
    }

    /** @param spots gets what is drawn from here on; null for nobody */
    static void read(Spots spots) {
        GameFont.spots = spots;
        if (spots != null) {
            // The same for all of a frame, and OpenGL is slow to say it.
            GL11.glGetFloatv(PROJECTION, projection);
        }
    }

    /** @return the one that stands in for it, which may be itself */
    static GameFont of(Font font) {
        return font instanceof GameFont ? (GameFont) font : ALL.computeIfAbsent(font, GameFont::new);
    }

    /** What a font is made with. Mods may have given it more of a kind, which come later. */
    private static Object of(Font font, Class<?> type) {
        try {
            for (Field field : Font.class.getDeclaredFields()) {
                if (field.getType() == type && !Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    return field.get(font);
                }
            }
        } catch (IllegalAccessException impossible) {
            throw new IllegalStateException(impossible);
        }
        throw new IllegalStateException("a font is made in another way");
    }

    @Override
    public int drawInBatch(String text, float x, float y, int color, boolean hasShadow, Matrix4f pose, MultiBufferSource buffers,
            boolean isThrough, int background, int light, boolean isMixed) {
        int end = font.drawInBatch(text, x, y, color, hasShadow, pose, buffers, isThrough, background, light, isMixed);
        if (spots != null) {
            see(text, null, x, y, hasShadow ? end - 1 : end, pose);
        }
        return end;
    }

    @Override
    public int drawInBatch(FormattedCharSequence line, float x, float y, int color, boolean hasShadow, Matrix4f pose, MultiBufferSource buffers,
            boolean isThrough, int background, int light) {
        int end = font.drawInBatch(line, x, y, color, hasShadow, pose, buffers, isThrough, background, light);
        if (spots != null) {
            see(null, line, x, y, hasShadow ? end - 1 : end, pose);
        }
        return end;
    }

    /** Where that is in the window, wherever the game and mods have turned and moved it to. @param text null for a {@code line} */
    private void see(String text, FormattedCharSequence line, float x, float y, float right, Matrix4f pose) {
        try {
            Window window = Minecraft.getInstance().getWindow();
            GL11.glGetFloatv(MODEL_VIEW, moved);
            float fromX = Float.MAX_VALUE;
            float fromY = Float.MAX_VALUE;
            float toX = -Float.MAX_VALUE;
            float toY = -Float.MAX_VALUE;
            for (int i = 0; i < 4; i++) {
                corner.set((i & 1) == 0 ? x : right, (i & 2) == 0 ? y : y + LINE, 0, 1);
                corner.transform(pose);
                transform(moved);
                transform(projection);
                float across = (corner.x() / corner.w() + 1) / 2 * window.getWidth();
                float down = (1 - corner.y() / corner.w()) / 2 * window.getHeight();
                fromX = Math.min(fromX, across);
                fromY = Math.min(fromY, down);
                toX = Math.max(toX, across);
                toY = Math.max(toY, down);
            }
            spots.add(text == null ? GameLine.of(line) : spots.seen(text), fromX, fromY, toX, toY, Cut.now(window.getHeight()), spots.tooltip());
        } catch (IllegalAccessException | RuntimeException | LinkageError problem) {
            spots.failed(problem);
            spots = null;
        }
    }

    private void transform(float[] matrix) {
        float x = corner.x();
        float y = corner.y();
        float z = corner.z();
        float w = corner.w();
        corner.set(matrix[0] * x + matrix[4] * y + matrix[8] * z + matrix[12] * w, matrix[1] * x + matrix[5] * y + matrix[9] * z + matrix[13] * w,
                matrix[2] * x + matrix[6] * y + matrix[10] * z + matrix[14] * w, matrix[3] * x + matrix[7] * y + matrix[11] * z + matrix[15] * w);
    }
}
