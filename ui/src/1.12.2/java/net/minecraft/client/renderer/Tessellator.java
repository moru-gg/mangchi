package net.minecraft.client.renderer;

public class Tessellator {
    public static native Tessellator getInstance();

    public native BufferBuilder getBuffer();

    public native void draw();
}
