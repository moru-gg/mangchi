package net.minecraft.client.renderer.texture;

import com.mojang.blaze3d.platform.NativeImage;

public class DynamicTexture {
    public DynamicTexture(NativeImage image) {}

    public native int getId();

    public native void setFilter(boolean smooth, boolean mipmap);

    public native void upload();

    public native void close();
}
