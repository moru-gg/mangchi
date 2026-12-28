package gg.moru.mangchi;

import gg.moru.mangchi.core.About;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.NameStyle;
import gg.moru.mangchi.core.Pack;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.core.Switch;
import gg.moru.mangchi.font.GameFonts;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.language.ChosenLanguage;
import gg.moru.mangchi.language.LanguageRewriter;
import gg.moru.mangchi.mods.McJtyRewriter;
import gg.moru.mangchi.mods.RefinedTypes;
import gg.moru.mangchi.mods.RepairRewriter;
import gg.moru.mangchi.modpack.BookPages;
import gg.moru.mangchi.modpack.BookRewriter;
import gg.moru.mangchi.modpack.ComponentRewriter;
import gg.moru.mangchi.modpack.ConfigRewriter;
import gg.moru.mangchi.modpack.JoinMessageRewriter;
import gg.moru.mangchi.modpack.MenuRewriter;
import gg.moru.mangchi.modpack.QuestRewriter;
import gg.moru.mangchi.modpack.QuestText;
import gg.moru.mangchi.modpack.ScriptRewriter;
import gg.moru.mangchi.modpack.SplashRewriter;
import gg.moru.mangchi.pack.BuiltInPack;
import gg.moru.mangchi.pack.PackRewriter;
import gg.moru.mangchi.picture.GameTextures;
import gg.moru.mangchi.picture.TextureRewriter;
import gg.moru.mangchi.screen.Entrance;
import gg.moru.mangchi.screen.ScreenRewriter;
import gg.moru.mangchi.search.Search;
import gg.moru.mangchi.search.SearchRewriter;
import gg.moru.mangchi.text.Edited;
import gg.moru.mangchi.text.English;
import gg.moru.mangchi.text.EnglishNames;
import gg.moru.mangchi.text.GameLanguage;
import gg.moru.mangchi.text.ItemRewriter;
import gg.moru.mangchi.text.NameRewriter;
import gg.moru.mangchi.text.KeptRewriter;
import gg.moru.mangchi.text.OwnRewriter;
import gg.moru.mangchi.text.PiecesRewriter;
import gg.moru.mangchi.text.TextInCode;
import gg.moru.mangchi.text.TitleRewriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** What every way in does once it knows the game. */
public final class Start {
    /** What can be turned off in the settings file: texts of the modpack that are only known by what they say. */
    private static final String ANY_FILE = "texts";

    private Start() {}

    /** @return what has to see the game's classes; the way in arranges that */
    public static List<ClassRewriter> with(Game game) {
        game.getLog().info(About.VERSION + (About.COMMIT.isEmpty() ? "" : " (" + About.COMMIT + ")") + ", " + game);
        Names.of(game);
        game.setLines(GameLanguage::ownFile);
        Supply translations = new Supply(game);
        translations.whenChanged(GameLanguage::readAgain);
        translations.whenBooksChanged(BookPages::readAgain);
        translations.start();
        ChosenLanguage.decide(translations);
        BuiltInPack.from(translations);
        GameFonts.start(translations);
        List<ClassRewriter> rewriters = all(game, translations);
        Edited.from(translations);
        turn(translations);
        translations.whenTurned(() -> turn(translations));
        return rewriters;
    }

    /**
     * All there are, for every game. One whose places this game doesn't have wants none of its classes, so nobody has to
     * know here which version this is.
     */
    public static List<ClassRewriter> all(Game game, Supply translations) {
        List<ClassRewriter> rewriters = new ArrayList<>();
        rewriters.add(new LanguageRewriter());
        rewriters.add(new PackRewriter());
        rewriters.add(TextInCode.start(game, () -> {
            Pack pack = translations.getPack();
            return pack == null ? Collections.emptyMap() : pack.getEnglish();
        }));
        rewriters.add(QuestRewriter.start(game));
        rewriters.add(MenuRewriter.start());
        rewriters.add(BookRewriter.start(game));
        rewriters.add(ScriptRewriter.start());
        rewriters.add(new ConfigRewriter());
        rewriters.add(new ComponentRewriter());
        rewriters.add(new SplashRewriter());
        rewriters.add(new JoinMessageRewriter());
        rewriters.add(McJtyRewriter.start(game));
        rewriters.add(new RepairRewriter(translations::isOn, game.getLog()));
        RefinedTypes.start();
        rewriters.add(new ItemRewriter());
        rewriters.add(new NameRewriter());
        if (translations.isOn(ANY_FILE)) {
            rewriters.add(OwnRewriter.start(translations));
            rewriters.add(KeptRewriter.start(game.getLog()));
            rewriters.add(TitleRewriter.start(game));
            rewriters.add(PiecesRewriter.start(game));
        }
        rewriters.add(TextureRewriter.start(game, translations));
        rewriters.add(ScreenRewriter.start(game, translations));
        rewriters.addAll(gg.moru.mangchi.typing.Rewriters.all(game, translations));
        rewriters.add(SearchRewriter.start(game, translations));
        rewriters.addAll(gg.moru.mangchi.v1_12.Rewriters.all(game, translations));
        rewriters.addAll(gg.moru.mangchi.v1_16.Rewriters.all(game, translations));
        rewriters.addAll(gg.moru.mangchi.v1_18.Rewriters.all(game, translations));
        rewriters.addAll(gg.moru.mangchi.v26.Rewriters.all(game, translations));
        return rewriters;
    }

    private static void turn(Supply translations) {
        GameLanguage.showCode(translations.isOn(Switch.CODE));
        QuestText.show(translations.isOn(Switch.QUESTS));
        // The files of the quests are among those, and who wants them in English would get them in Korean here.
        GameLanguage.showFiles(translations.isOn(Switch.QUESTS) && translations.isOn(ANY_FILE));
        GameTextures.show(translations.getPictureKinds());
        Search.show(translations.isOn(Switch.SEARCH));
        NameStyle names = translations.getNames();
        EnglishNames.show(names, translations.getLog());
        English.want(names != NameStyle.ALONE || !translations.isOn(Switch.QUESTS), translations.getLog());
        GameLanguage.useAgain();
        Edited.turn();
        gg.moru.mangchi.typing.Rewriters.turn(translations);
        Entrance.turn(translations);
    }
}
