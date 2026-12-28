package net.minecraft.client.gui.components;

import net.minecraft.client.gui.GuiGraphics;

public abstract class AbstractWidget {
    public boolean visible;

    public native int getX();

    public native int getY();

    public native int getWidth();

    public native int getHeight();

    public native void setX(int x);

    public native void setY(int y);

    public native void setWidth(int width);

    public native void render(GuiGraphics graphics, int mouseX, int mouseY, float partial);

    public native boolean mouseClicked(double x, double y, int button);

    public native boolean isMouseOver(double x, double y);
}
