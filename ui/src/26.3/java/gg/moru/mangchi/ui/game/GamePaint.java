package gg.moru.mangchi.ui.game;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;

/** The rectangles, with what paints them where this version has it. */
final class GamePaint extends GameQuads {
    GamePaint(DynamicTexture picture, float[] places, int[] colors, float pixel) {
        super(TextureSetup.singleTexture(picture.getTextureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)), places, colors, pixel);
    }

    @Override
    public RenderPipeline pipeline() {
        return RenderPipelines.GUI_TEXTURED;
    }
}
