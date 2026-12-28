package net.minecraft.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundHandler;

public class GuiButton extends Gui {
    public int width;
    public int height;
    public int x;
    public int y;
    public boolean visible;

    public GuiButton(int id, int x, int y, int width, int height, String text) {}

    public native void drawButton(Minecraft game, int mouseX, int mouseY, float partial);

    public native boolean mousePressed(Minecraft game, int mouseX, int mouseY);

    public native void playPressSound(SoundHandler sounds);
}
