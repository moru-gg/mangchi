package gg.moru.mangchi.v1_16;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.modpack.BookPages;
import java.util.Arrays;
import java.util.List;

/** What 1.16.5 does in another way than the versions the other rewriters are for. */
public final class Rewriters {
    private Rewriters() {}

    public static List<ClassRewriter> all(Game game, Supply translations) {
        BookPages.from(translations::getPack);
        if (game.getVersion().equals("1.16.5")) {
            Awake.keep();
        }
        return Arrays.asList(new PageRewriter(), new ScriptRewriter());
    }
}
