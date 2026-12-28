package net.minecraft.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Matrix4f;
import java.util.function.Function;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.FormattedCharSequence;

public class Font {
    public Font(Function<?, ?> fonts, boolean isStrict) {}

    public native int width(String line);

    public native int width(FormattedCharSequence line);

    public native int draw(PoseStack pose, String line, float x, float y, int color);

    public native int drawInBatch(String line, float x, float y, int color, boolean shadow, Matrix4f pose, MultiBufferSource buffers,
            boolean isThrough, int background, int light, boolean isMixed);

    public native int drawInBatch(FormattedCharSequence line, float x, float y, int color, boolean shadow, Matrix4f pose, MultiBufferSource buffers,
            boolean isThrough, int background, int light);

    public native void drawInBatch8xOutline(FormattedCharSequence line, float x, float y, int color, int edge, Matrix4f pose, MultiBufferSource buffers,
            int light);
}
