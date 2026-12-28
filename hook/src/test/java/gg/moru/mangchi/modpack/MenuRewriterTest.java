package gg.moru.mangchi.modpack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.hook.ClassRewriter;
import java.util.Collections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MenuRewriterTest {
    private static final String MOD = "de.keksuccino.fancymenu.customization.";
    private static final String BUTTON = MOD + "element.elements.button.custombutton.";
    private static final ClassRewriter REWRITER = MenuRewriter.start();

    private StandIn menu;

    @BeforeEach
    void open() {
        menu = new StandIn(REWRITER, MOD + "element", MOD + "layout", MOD + "layer", BUTTON.substring(0, BUTTON.length() - 1),
                MOD + "element.elements.text.v2", MOD + "element.elements.tooltip", MOD + "placeholder.placeholders.other");
        menu.add(MOD + "element.AbstractElement", "public static Object buildComponent(String text) { return text.replace('&', '$'); }");
        menu.add(BUTTON + "ButtonElement extends AbstractElement", "public String label; public String tooltip;"
                + "public ButtonElement(String label, String tooltip) { this.label = label; this.tooltip = tooltip; }"
                + "public Object label() { return buildComponent(label); }"
                + "public String tooltip() { return tooltip == null ? \"none\" : tooltip.replace(\"%n%\", \"\\n\"); }");
        menu.add(BUTTON + "ButtonElementBuilder",
                "public static String file(ButtonElement button) { return button.label + \" = \" + button.tooltip; }");
        for (String type : new String[] {"text.v2.Text", "tooltip.Tooltip"}) {
            menu.add(MOD + "element.elements." + type + "Element", "private volatile String text; private String last; public String drawn;"
                    + "public void set(String text) { this.text = text; }"
                    + "public String draw() { String now = text; if (last == null || !last.equals(now)) drawn = now; last = now; return drawn; }");
        }
        menu.add(MOD + "placeholder.placeholders.other.RandomTextPlaceholder",
                "public String getReplacementFor(Object text) { return text == null ? null : \"\" + text; }");
        menu.add(MOD + "layout.LayoutBase", "public String customMenuTitle;");
        menu.add(MOD + "layer.ScreenCustomizationLayer", "private final LayoutBase layoutBase = new LayoutBase();"
                + "public String title(String title) { layoutBase.customMenuTitle = title;"
                + " return layoutBase.customMenuTitle != null ? layoutBase.customMenuTitle : \"none\"; }");
        StandIn.speak("Quit", "나가기", "Leave the game.", "게임을 끝내요.", "For more", "더 보려면", "here", "여기", "Our Pack", "우리 팩");
    }

    @AfterEach
    void nothingWentWrong() {
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    @Test
    void showsWhatALayoutSays() {
        assertEquals("$c나가기", menu.run("return new ButtonElement(\"&cQuit\", null).label();"));
        assertEquals("{\"text\":\"나가기\",\"bold\":true}", menu.run(
                "return new ButtonElement(\"{\\\"text\\\":\\\"Quit\\\",\\\"bold\\\":true}\", null).label();"));
        assertEquals("게임을 끝내요.\nSee you", menu.run("return new ButtonElement(\"\", \"Leave the game.%n%See you\").tooltip();"));
        assertEquals("none", menu.run("return new ButtonElement(\"\", null).tooltip();"));
        assertEquals("우리 팩", menu.run("return new ScreenCustomizationLayer().title(\"Our Pack\");"));
        assertEquals("none", menu.run("return new ScreenCustomizationLayer().title(null);"));
    }

    @Test
    void aTextFollowsTheLanguage() {
        for (String type : new String[] {"TextElement", "TooltipElement"}) {
            StandIn.speak("For more", "더 보려면", "here", "여기");
            assertEquals("# 더 보려면 [여기](https://example.org/quit)\n더 볼게요", menu.run("var text = new " + type + "();"
                    + "text.set(\"# For more [here](https://example.org/quit)\"); String first = text.draw();"
                    + StandIn.class.getName() + ".speak(\"For more\", \"더 볼게요\"); return first + \"\\n\" + text.draw().substring(2, 7).trim();"));
        }
    }

    @Test
    void aWholeTextGoesBeforeItsPieces() {
        StandIn.speak("For more", "더 보려면", "For more\n[here](x), %player%!", "%player%님,\n[여기](x)에 더 있어요!", "Quit now", "지금 나가기");
        for (String text : new String[] {"For more%n%[here](x), %player%!", "For more\\n[here](x), %player%!"}) {
            assertEquals("%player%님,\n[여기](x)에 더 있어요!",
                    menu.run("var text = new TextElement(); text.set(\"" + text + "\"); return text.draw();"));
        }
        assertEquals("지금 나가기", menu.run("return new ButtonElement(\"Quit now\", null).label();"));
    }

    @Test
    void aLinePickedByChanceIsOne() {
        assertEquals("For now: 게임을 끝내요.", menu.run("return \"For now: \" + new RandomTextPlaceholder().getReplacementFor(\"Leave the game.\");"));
        assertEquals("null", menu.run("return new RandomTextPlaceholder().getReplacementFor(null);"));
    }

    @Test
    void theFileKeepsWhatIsWritten() {
        assertEquals("Quit = Leave the game.", menu.run("var quit = new ButtonElement(\"Quit\", \"Leave the game.\");"
                + "quit.label(); quit.tooltip(); return ButtonElementBuilder.file(quit);"));
    }
}
