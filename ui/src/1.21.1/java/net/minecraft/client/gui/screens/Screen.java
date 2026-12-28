package net.minecraft.client.gui.screens;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.network.chat.Component;

public abstract class Screen implements ContainerEventHandler {
    public int width;
    public int height;

    protected Screen(Component title) {}

    public native List<?> children();

    public final native void renderWithTooltip(GuiGraphics graphics, int mouseX, int mouseY, float partial);

    public native void render(GuiGraphics graphics, int mouseX, int mouseY, float partial);

    public native void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partial);

    public native void resize(Minecraft game, int width, int height);

    public native void removed();

    public native void onClose();

    public native boolean isPauseScreen();

    public native boolean mouseClicked(double x, double y, int button);

    public native boolean mouseReleased(double x, double y, int button);

    public native boolean mouseScrolled(double x, double y, double across, double lines);

    public native boolean keyPressed(int key, int scan, int modifiers);

    public native boolean charTyped(char letter, int modifiers);
}
