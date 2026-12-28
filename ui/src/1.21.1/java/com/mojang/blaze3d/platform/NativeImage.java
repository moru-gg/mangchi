package com.mojang.blaze3d.platform;

import java.io.IOException;
import java.io.InputStream;

public final class NativeImage implements AutoCloseable {
    public NativeImage(int width, int height, boolean clear) {}

    public static native NativeImage read(InputStream file) throws IOException;

    public native int getWidth();

    public native int getHeight();

    public native int getPixelRGBA(int x, int y);

    public native void setPixelRGBA(int x, int y, int abgr);

    @Override
    public native void close();
}
