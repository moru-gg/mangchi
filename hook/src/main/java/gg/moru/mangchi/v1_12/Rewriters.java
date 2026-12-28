package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.ClassRewriter;
import java.util.Arrays;
import java.util.List;

/** What 1.12.2 does in another way than the versions the other rewriters are for. */
public final class Rewriters {
    private Rewriters() {}

    public static List<ClassRewriter> all(Game game, Supply translations) {
        OldRows.start(game.getLog());
        OldNames.start(game.getLog());
        OldChat.start(game.getLog());
        OldInput.start(translations);
        OldTyping.start(game.getLog());
        OldPack.from(translations);
        return Arrays.asList(
                new OldLanguages(),
                new OldPacks(),
                new OldScreens(),
                new OldItems(),
                new OldNameRewriter(),
                OldQuests.start(game.getLog()),
                new OldScripts(),
                OldGuides.start(game.getLog()),
                OldLetters.start(translations),
                new OldTexts(),
                new OldPictures());
    }
}
