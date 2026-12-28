package com.mojang.blaze3d.platform;

public final class Window {
    public native long getWindow();

    public native int getWidth();

    public native int getHeight();

    public native int getScreenWidth();

    public native int getScreenHeight();

    public native double getGuiScale();
}
