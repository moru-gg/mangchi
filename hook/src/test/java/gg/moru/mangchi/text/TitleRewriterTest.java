package gg.moru.mangchi.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import java.nio.file.Paths;
import java.util.Collections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** One word is enough for the title of an advancement, for nobody types those. */
class TitleRewriterTest {
    private static final String CONTENTS = "net.minecraft.network.chat.contents.LiteralContents";

    @AfterEach
    void nothingWentWrong() {
        StandIn.likeMojang("1.20.1");
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    private static StandIn game(String component) {
        StandIn game = new StandIn(TitleRewriter.start(new Game(Loader.FORGE, "1.20.1", Paths.get("."), StandIn.LOG)),
                "net.minecraft.network.chat", "gg.moru.mangchi.text");
        game.add("net.minecraft.network.chat.Component", component);
        game.add("net.minecraft.advancements.DisplayInfo", "public final Component title; public DisplayInfo(int icon, Component title, Component text) { this.title = title; }");
        return game;
    }

    @Test
    void aTitleIsKnownByOneWord() {
        StandIn.likeMojang("1.20.1");
        StandIn game = game("public final Object contents; public Component(Object contents) { this.contents = contents; } public Object getContents() { return contents; }");
        game.add(CONTENTS, "private final String text; public LiteralContents(String text) { this.text = text; } public String text() { return text; }");
        StandIn.speak("Prestige", "프레스티지");
        String made = "var text = new " + CONTENTS + "(new String(\"%s\")); new net.minecraft.advancements.DisplayInfo(0, new Component(text), new Component(7)); return Drawn.text(text.text());";
        assertEquals("프레스티지", game.run(String.format(made, "Prestige")));
        assertEquals("Hoarder", game.run(String.format(made, "Hoarder")));
        assertEquals("Prestige", game.run("return Drawn.text(new " + CONTENTS + "(new String(\"Prestige\")).text());"));
    }

    @Test
    void soIsOneThatIsATextItself() {
        StandIn.likeMojang("1.18.2");
        StandIn game = game("");
        game.add("net.minecraft.network.chat.TextComponent extends Component", "private final String text; public TextComponent(String text) { this.text = text; } public String getText() { return text; }");
        StandIn.speak("Prestige", "프레스티지");
        assertEquals("프레스티지", game.run("var text = new TextComponent(new String(\"Prestige\")); new net.minecraft.advancements.DisplayInfo(0, text, text); return Drawn.text(text.getText());"));
    }
}
