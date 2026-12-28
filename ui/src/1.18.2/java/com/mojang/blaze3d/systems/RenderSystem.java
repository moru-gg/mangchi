package com.mojang.blaze3d.systems;

import com.mojang.math.Matrix4f;
import java.util.function.Supplier;
import net.minecraft.client.renderer.ShaderInstance;

public class RenderSystem {
    public static native void clear(int what, boolean isMac);

    public static native Matrix4f getModelViewMatrix();

    public static native Matrix4f getProjectionMatrix();

    public static native void enableBlend();

    public static native void defaultBlendFunc();

    public static native void disableDepthTest();

    public static native void enableDepthTest();

    public static native void enableScissor(int x, int y, int width, int height);

    public static native void disableScissor();

    public static native void setShader(Supplier<ShaderInstance> shader);

    public static native void setShaderTexture(int unit, int texture);

    public static native void setShaderColor(float red, float green, float blue, float alpha);
}
