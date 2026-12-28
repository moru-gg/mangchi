package com.mojang.blaze3d.vertex;

public class Tesselator {
    public static native Tesselator getInstance();

    public native BufferBuilder begin(VertexFormat.Mode mode, VertexFormat format);
}
