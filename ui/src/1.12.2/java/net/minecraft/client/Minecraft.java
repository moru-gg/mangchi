package net.minecraft.client;

import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.toasts.GuiToast;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.resources.LanguageManager;
import net.minecraft.client.settings.GameSettings;

public class Minecraft {
    public GuiScreen currentScreen;
    public FontRenderer fontRenderer;
    public WorldClient world;
    public EntityPlayerSP player;
    public GameSettings gameSettings;
    public int displayWidth;
    public int displayHeight;

    public static native Minecraft getMinecraft();

    public native void displayGuiScreen(GuiScreen screen);

    public native LanguageManager getLanguageManager();

    public native SoundHandler getSoundHandler();

    public native GuiToast getToastGui();
}
