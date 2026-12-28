package gg.moru.mangchi.ui.game;

import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;

/** Puts a line together again that the game has taken apart into letters, each with a color. */
final class GameLine implements FormattedCharSink {
    private final StringBuilder letters = new StringBuilder();

    private GameLine() {}

    static String of(FormattedCharSequence line) {
        GameLine all = new GameLine();
        line.accept(all);
        return all.letters.toString();
    }

    @Override
    public boolean accept(int index, Style style, int letter) {
        letters.appendCodePoint(letter);
        return true;
    }
}
