package net.minecraftforge.fml.client;

import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

public interface IModGuiFactory {
    void initialize(Minecraft game);

    boolean hasConfigGui();

    GuiScreen createConfigGui(GuiScreen before);

    Set<RuntimeOptionCategoryElement> runtimeGuiCategories();

    class RuntimeOptionCategoryElement {}
}
