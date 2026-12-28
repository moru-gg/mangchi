package com.mojang.blaze3d.platform;

import java.io.IOException;
import java.io.InputStream;

public final class NativeImage implements AutoCloseable {
    public NativeImage(int width, int height, boolean clear) {}

    public static native NativeImage read(InputStream file) throws IOException;

    public native int getWidth();

    public native int getHeight();

    public native int getPixel(int x, int y);

    public native int[] getPixels();

    public native void setPixel(int x, int y, int argb);

    @Override
    public native void close();
}
