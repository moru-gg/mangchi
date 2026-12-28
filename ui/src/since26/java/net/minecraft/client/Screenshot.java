package net.minecraft.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.function.Consumer;

public class Screenshot {
    public static native void takeScreenshot(RenderTarget of, Consumer<NativeImage> then);
}
