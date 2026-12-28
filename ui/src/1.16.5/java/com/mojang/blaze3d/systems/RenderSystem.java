package com.mojang.blaze3d.systems;

public class RenderSystem {
    public static native void clear(int what, boolean isMac);

    public static native void enableBlend();

    public static native void disableBlend();

    public static native void defaultBlendFunc();

    public static native void enableDepthTest();

    public static native void disableDepthTest();

    public static native void enableAlphaTest();

    public static native void disableAlphaTest();

    public static native void enableTexture();

    public static native void disableLighting();

    public static native void bindTexture(int texture);

    public static native void enableScissor(int x, int y, int width, int height);

    public static native void disableScissor();
}
