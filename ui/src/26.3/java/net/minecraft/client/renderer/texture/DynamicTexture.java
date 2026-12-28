package net.minecraft.client.renderer.texture;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.function.Supplier;

public class DynamicTexture {
    public DynamicTexture(Supplier<String> label, NativeImage picture) {}

    public native void upload();

    public native void close();

    public native GpuTextureView getTextureView();
}
