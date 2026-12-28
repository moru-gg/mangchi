package net.minecraft.client.renderer.state.gui;

import java.util.function.Consumer;

public class GuiRenderState {
    public native void addGuiElement(GuiElementRenderState element);

    public native void forEachText(Consumer<GuiTextRenderState> action);
}
