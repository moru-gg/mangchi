package net.minecraft.client.gui;

import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2fStack;

public class GuiGraphicsExtractor {
    public native Matrix3x2fStack pose();

    public native void nextStratum();

    public native void enableScissor(int left, int top, int right, int bottom);

    public native void disableScissor();

    public native void fill(int left, int top, int right, int bottom, int color);

    public native void text(Font font, String line, int x, int y, int color, boolean shadow);

    public native void setTooltipForNextFrame(Font font, Component line, int mouseX, int mouseY);

    public native void extractDeferredElements(int mouseX, int mouseY, float partial);
}
