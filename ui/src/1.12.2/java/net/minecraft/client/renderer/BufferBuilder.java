package net.minecraft.client.renderer;

import net.minecraft.client.renderer.vertex.VertexFormat;

public class BufferBuilder {
    public native void begin(int kind, VertexFormat format);

    public native BufferBuilder pos(double x, double y, double z);

    public native BufferBuilder tex(double u, double v);

    public native BufferBuilder color(int red, int green, int blue, int alpha);

    public native void endVertex();
}
