package net.minecraft.client.gui.components;

import com.mojang.blaze3d.vertex.PoseStack;

public abstract class AbstractWidget {
    public int x;
    public int y;
    public boolean visible;

    public native int getWidth();

    public native int getHeight();

    public native void setWidth(int width);

    public native void render(PoseStack stack, int mouseX, int mouseY, float partial);

    public native boolean mouseClicked(double x, double y, int button);

    public native boolean isMouseOver(double x, double y);
}
