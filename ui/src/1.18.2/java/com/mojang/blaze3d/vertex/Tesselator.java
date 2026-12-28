package com.mojang.blaze3d.vertex;

public class Tesselator {
    public static native Tesselator getInstance();

    public native BufferBuilder getBuilder();

    public native void end();
}
