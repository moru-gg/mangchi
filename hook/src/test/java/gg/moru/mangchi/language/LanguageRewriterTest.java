package gg.moru.mangchi.language;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Supply;
import java.nio.file.Path;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LanguageRewriterTest {
    /** Language Reload has a method in there that takes a string as well, and belongs to no object. */
    @Test
    void aLanguageIsChosenByTheGameAndNotByWhatAModPutsBesideIt(@TempDir Path folder) {
        StandIn.likeMojang("1.20.1");
        StandIn game = new StandIn(new LanguageRewriter(), "net.minecraft.client.resources.language");
        game.add("net.minecraft.client.resources.language.LanguageManager", "public void setSelected(String code) { } "
                + "private static void ofAMod(String system) { } public static void reload(String system) { ofAMod(system); }");
        Supply supply = new Supply(new Game(Loader.FABRIC, "1.20.1", folder, StandIn.LOG));
        ChosenLanguage.decide(supply);
        game.run("new LanguageManager().setSelected(\"ja_jp\"); LanguageManager.reload(\"de_de\"); return null;");
        assertEquals("ja_jp", supply.getLanguage());
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }
}
