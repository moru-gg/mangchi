package net.minecraft.client.renderer;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.state.GameRenderState;

public class GameRenderer {
    public native GameRenderState gameRenderState();

    public native RenderTarget mainRenderTarget();
}
