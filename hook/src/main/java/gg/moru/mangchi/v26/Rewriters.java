package gg.moru.mangchi.v26;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.ClassRewriter;
import java.util.Arrays;
import java.util.List;

/** What 26.1 and later do in another way than the versions the other rewriters are for. */
public final class Rewriters {
    private Rewriters() {}

    public static List<ClassRewriter> all(Game game, Supply translations) {
        return Arrays.asList(new PressRewriter(), new EventRewriter());
    }
}
