package net.minecraftforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.screens.Screen;

public class ForgeHooksClient {
    public static native void drawScreen(Screen screen, PoseStack stack, int mouseX, int mouseY, float partial);
}
