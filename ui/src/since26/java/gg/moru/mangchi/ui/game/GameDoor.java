package gg.moru.mangchi.ui.game;

import gg.moru.mangchi.ui.Door;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** What a list of mods opens for us. It wants a screen, whether or not somebody goes there, so this one costs nothing. */
public final class GameDoor extends Screen implements Door {
    private final Screen before;
    private final Runnable open;
    private boolean isUsed;

    public GameDoor(Object before, Runnable open) {
        super(Component.empty());
        this.before = (Screen) before;
        this.open = open;
    }

    @Override
    public Object before() {
        return before;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial) {
        if (isUsed) {
            // Ours has not opened.
            GameNow.show(Minecraft.getInstance(), before);
            return;
        }
        isUsed = true;
        open.run();
    }
}
