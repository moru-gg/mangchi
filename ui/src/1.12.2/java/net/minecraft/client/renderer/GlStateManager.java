package net.minecraft.client.renderer;

import java.nio.IntBuffer;

public class GlStateManager {
    public static native int generateTexture();

    public static native void bindTexture(int texture);

    public static native void deleteTexture(int texture);

    public static native void glTexParameteri(int target, int what, int value);

    public static native void glTexImage2D(
            int target, int level, int inside, int width, int height, int border, int format, int type, IntBuffer pixels);

    public static native void glTexSubImage2D(
            int target, int level, int x, int y, int width, int height, int format, int type, IntBuffer pixels);

    public static native void enableTexture2D();

    public static native void disableLighting();

    public static native void disableFog();

    public static native void enableDepth();

    public static native void disableDepth();

    public static native void enableAlpha();

    public static native void disableAlpha();

    public static native void enableBlend();

    public static native void tryBlendFuncSeparate(int from, int to, int fromAlpha, int toAlpha);

    public static native void color(float red, float green, float blue, float alpha);

    public static native void pushMatrix();

    public static native void popMatrix();

    public static native void translate(float x, float y, float z);

    public static native void scale(float x, float y, float z);
}
