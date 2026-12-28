package net.minecraft.client.gui.screens;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.network.chat.Component;

public abstract class Screen implements GuiEventListener {
    public int width;
    public int height;

    protected Screen(Component title) {}

    public native List<?> children();

    public final native void extractRenderStateWithTooltipAndSubtitles(
            GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial);

    public native void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial);

    public native void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial);

    public native void resize(int width, int height);

    public native void removed();

    public native void onClose();

    public native boolean isPauseScreen();

    public native boolean mouseClicked(MouseButtonEvent event, boolean isSecond);

    public native boolean mouseReleased(MouseButtonEvent event);

    public native boolean mouseScrolled(double x, double y, double across, double lines);

    public native boolean keyPressed(KeyEvent event);

    public native boolean charTyped(CharacterEvent event);

    public native boolean preeditUpdated(PreeditEvent event);
}
