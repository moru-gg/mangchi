package net.minecraft.client.gui.render;

import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;

public final class TextureSetup {
    private TextureSetup() {}

    public static native TextureSetup singleTexture(GpuTextureView texture, GpuSampler sampler);
}
