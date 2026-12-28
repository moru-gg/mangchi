package com.mojang.blaze3d.systems;

import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;

public class SamplerCache {
    public native GpuSampler getClampToEdge(FilterMode filter);
}
