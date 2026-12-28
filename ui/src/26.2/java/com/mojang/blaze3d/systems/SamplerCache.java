package com.mojang.blaze3d.systems;

import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;

public class SamplerCache {
    public native GpuSampler getClampToEdge(FilterMode filter);
}
