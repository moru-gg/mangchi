package net.minecraft.client.gui.render;

import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;

public final class TextureSetup {
    private TextureSetup() {}

    public static native TextureSetup singleTexture(GpuTextureView texture, GpuSampler sampler);
}
