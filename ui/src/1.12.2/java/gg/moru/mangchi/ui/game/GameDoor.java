package gg.moru.mangchi.ui.game;

import gg.moru.mangchi.ui.Door;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

/** What the list of mods opens for us. It wants a screen, and this one costs nothing. */
public final class GameDoor extends GuiScreen implements Door {
    private final GuiScreen before;
    private final Runnable open;
    private boolean isUsed;

    public GameDoor(Object before, Runnable open) {
        this.before = (GuiScreen) before;
        this.open = open;
    }

    @Override
    public Object before() {
        return before;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partial) {
        if (isUsed) {
            // Ours has not opened.
            Minecraft.getMinecraft().displayGuiScreen(before);
            return;
        }
        isUsed = true;
        open.run();
    }
}
