package net.minecraft.client.gui;

import java.util.List;
import net.minecraft.client.Minecraft;

public abstract class GuiScreen extends Gui {
    public int width;
    public int height;
    /** Not for everybody, but for the classes beside it, among which ours are. */
    public List<GuiButton> buttonList;

    public native void initGui();

    public native void drawScreen(int mouseX, int mouseY, float partial);

    public native void drawDefaultBackground();

    public native void drawHoveringText(String text, int x, int y);

    public native void handleMouseInput();

    protected native void keyTyped(char letter, int key);

    public native void onGuiClosed();

    public native void onResize(Minecraft game, int width, int height);

    public native boolean doesGuiPauseGame();

    public static native boolean isCtrlKeyDown();

    public static native boolean isShiftKeyDown();

    public static native boolean isAltKeyDown();

    public static native String getClipboardString();

    public static native void setClipboardString(String text);
}
