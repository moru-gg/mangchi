package net.minecraft.client.gui;

import java.util.function.Function;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

public class Font {
    public Font(Function<?, ?> fonts, boolean isStrict) {}

    public native int width(String line);

    public native int width(FormattedCharSequence line);

    public native int drawInBatch(String line, float x, float y, int color, boolean shadow, Matrix4f pose, MultiBufferSource buffers,
            DisplayMode mode, int background, int light, boolean isMixed);

    public native int drawInBatch(FormattedCharSequence line, float x, float y, int color, boolean shadow, Matrix4f pose, MultiBufferSource buffers,
            DisplayMode mode, int background, int light);

    public native void drawInBatch8xOutline(FormattedCharSequence line, float x, float y, int color, int edge, Matrix4f pose, MultiBufferSource buffers,
            int light);

    public enum DisplayMode {}
}
