package net.minecraft.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;

public class GuiComponent {
    public static native void fill(PoseStack pose, int left, int top, int right, int bottom, int color);

    public static native void drawString(PoseStack pose, Font font, String line, int x, int y, int color);
}
