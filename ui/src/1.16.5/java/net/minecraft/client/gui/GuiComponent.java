package net.minecraft.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;

public abstract class GuiComponent {
    public static native void fill(PoseStack stack, int left, int top, int right, int bottom, int color);
}
