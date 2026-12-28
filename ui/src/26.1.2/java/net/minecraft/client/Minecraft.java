package net.minecraft.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.TextInputManager;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.language.LanguageManager;

public class Minecraft {
    public final Font font = null;
    public final GameRenderer gameRenderer = null;
    public final KeyboardHandler keyboardHandler = null;
    public final MouseHandler mouseHandler = null;
    public final Options options = null;
    public ClientLevel level;
    public Screen screen;

    public static native Minecraft getInstance();

    public native Window getWindow();

    public native RenderTarget getMainRenderTarget();

    public native ToastManager getToastManager();

    public native void setScreen(Screen screen);

    public native Overlay getOverlay();

    public native LanguageManager getLanguageManager();

    public native TextInputManager textInputManager();

    public native void onTextInputFocusChange(GuiEventListener listener, boolean isWriting);

    public native void schedule(Runnable action);
}
