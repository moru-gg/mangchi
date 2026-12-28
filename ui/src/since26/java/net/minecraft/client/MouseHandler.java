package net.minecraft.client;

import com.mojang.blaze3d.platform.Window;

public class MouseHandler {
    public native double xpos();

    public native double ypos();

    /** Since 26.3. Before it was nobody else's. */
    public native void onMove(long window, double x, double y, double across, double down);

    public native double getScaledXPos(Window window);

    public native double getScaledYPos(Window window);
}
