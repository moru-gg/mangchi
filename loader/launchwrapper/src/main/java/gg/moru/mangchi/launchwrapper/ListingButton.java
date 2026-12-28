package gg.moru.mangchi.launchwrapper;

import gg.moru.mangchi.screen.Entrance;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.client.IModGuiFactory;

/** The button beside {@link Listing}, which opens our screens. */
public final class ListingButton implements IModGuiFactory {
    @Override
    public void initialize(Minecraft game) {}

    @Override
    public boolean hasConfigGui() {
        return true;
    }

    @Override
    public GuiScreen createConfigGui(GuiScreen before) {
        return (GuiScreen) Entrance.door(before);
    }

    /** Null for none, as Forge's own says it. */
    @Override
    public Set<RuntimeOptionCategoryElement> runtimeGuiCategories() {
        return null;
    }
}
