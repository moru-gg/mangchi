package net.minecraft.client.gui.components;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;

public abstract class AbstractWidget {
    public boolean visible;

    public native int getX();

    public native int getY();

    public native int getWidth();

    public native int getHeight();

    public native void setX(int x);

    public native void setY(int y);

    public native void setWidth(int width);

    public final native void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial);

    public native boolean mouseClicked(MouseButtonEvent event, boolean isSecond);

    public native boolean isMouseOver(double x, double y);
}
