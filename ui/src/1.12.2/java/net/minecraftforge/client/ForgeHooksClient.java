package net.minecraftforge.client;

import net.minecraft.client.gui.GuiScreen;

public class ForgeHooksClient {
    public static native void drawScreen(GuiScreen screen, int mouseX, int mouseY, float partial);
}
