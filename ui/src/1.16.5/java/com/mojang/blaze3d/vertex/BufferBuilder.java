package com.mojang.blaze3d.vertex;

public abstract class BufferBuilder implements VertexConsumer {
    public native void begin(int mode, VertexFormat format);
}
