package net.minecraft.client.gui;

import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;

public class Gui {
    public final Hud hud = null;

    public native Screen screen();

    public native void setScreen(Screen screen);

    public native Overlay overlay();

    public native ToastManager toastManager();
}
