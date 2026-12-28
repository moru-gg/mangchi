package net.minecraft.client;

import com.mojang.blaze3d.platform.TextInputManager;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.language.LanguageManager;

public class Minecraft {
    public final Font font = null;
    public final GameRenderer gameRenderer = null;
    public final Gui gui = null;
    public final KeyboardHandler keyboardHandler = null;
    public final MouseHandler mouseHandler = null;
    public final Options options = null;
    public ClientLevel level;

    public static native Minecraft getInstance();

    public native Window getWindow();

    public native LanguageManager getLanguageManager();

    public native TextInputManager textInputManager();

    public native void onTextInputFocusChange(GuiEventListener listener, boolean isWriting);

    public native void schedule(Runnable action);
}
