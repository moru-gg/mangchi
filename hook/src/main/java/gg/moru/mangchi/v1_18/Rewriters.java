package gg.moru.mangchi.v1_18;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.modpack.BookPages;
import java.util.Collections;
import java.util.List;

/** What 1.18.2 and 1.19.2 do in another way than the versions the other rewriters are for. */
public final class Rewriters {
    private Rewriters() {}

    public static List<ClassRewriter> all(Game game, Supply translations) {
        BookPages.from(translations::getPack);
        return Collections.singletonList(new PageRewriter());
    }
}
