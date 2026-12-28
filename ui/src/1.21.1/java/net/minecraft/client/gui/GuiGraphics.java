package net.minecraft.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.network.chat.Component;

public class GuiGraphics {
    public native PoseStack pose();

    public native void flush();

    public native void drawManaged(Runnable draw);

    public native void fill(int left, int top, int right, int bottom, int color);

    public native int drawString(Font font, String line, int x, int y, int color, boolean shadow);

    public native void renderTooltip(Font font, Component line, int mouseX, int mouseY);
}
