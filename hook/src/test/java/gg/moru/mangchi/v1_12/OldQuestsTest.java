package gg.moru.mangchi.v1_12;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.text.GameLanguage;
import java.util.Collections;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Better Questing, with its class for texts and two of those that keep one. */
class OldQuestsTest {
    private static final String GUI = "betterquesting.api2.client.gui.";
    private static final String KEEPS = "private String text; public String drawn; public %s setText(String text) { this.text = text; %s }"
            + "public void drawPanel(int x, int y, float partial) { drawn = text; }";
    private StandIn game;

    @BeforeEach
    void start() {
        StandIn.likeForge("1.12.2");
        game = new StandIn(OldQuests.start(StandIn.LOG), "betterquesting.api2.utils", GUI + "panels.content", GUI + "controls");
        game.add("betterquesting.api2.utils.QuestTranslation", "public static String translate(String text, Object... values) {"
                + " return text.equals(\"quest.left\") ? values[0] + \" left\" : text; }");
        game.add(GUI + "panels.content.PanelTextBox", "public static final java.util.List<PanelTextBox> ALL = new java.util.ArrayList<>();"
                + "public PanelTextBox(Object place, String text, boolean fits) { setText(text); ALL.add(this); }" + String.format(KEEPS, "PanelTextBox", "return this;"));
        game.add(GUI + "controls.PanelButton", "public static PanelButton last;"
                + "public PanelButton(Object place, int id, String text) { this.text = text; last = this; }" + String.format(KEEPS, "void", ""));
        StandIn.speak("Stone Age", "석기 시대", "Mine a stone.", "돌을 캐요.");
    }

    @AfterEach
    void asEverywhereElse() {
        StandIn.likeMojang("1.20.1");
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    private String drawn() {
        return game.run("StringBuilder all = new StringBuilder(); for (PanelTextBox box : PanelTextBox.ALL) { box.drawPanel(0, 0, 0f); all.append(box.drawn).append(\" / \"); }"
                + "PanelButton.last.drawPanel(0, 0, 0f); return all + PanelButton.last.drawn;");
    }

    @Test
    void anOpenBookFollowsTheLanguage() {
        game.run("for (int i = 0; i < 2; i++) new PanelTextBox(null, QuestTranslation.translate(\"Stone Age\"), true);"
                + "new PanelTextBox(null, \"Stone Age\", true); new PanelTextBox(null, QuestTranslation.translate(\"quest.left\", 3), false);"
                + "new PanelButton(null, 1, QuestTranslation.translate(\"Mine a stone.\")); return null;");
        assertEquals("석기 시대 / 석기 시대 / Stone Age / 3 left / 돌을 캐요.", drawn());
        GameLanguage.use((Function<String, String>) key -> key);
        assertEquals("Stone Age / Stone Age / Stone Age / 3 left / Mine a stone.", drawn());
        StandIn.speak("Stone Age", "돌의 시대", "Mine a stone.", "돌을 캐요.");
        assertEquals("돌의 시대 / 돌의 시대 / Stone Age / 3 left / 돌을 캐요.", drawn(), "two boxes with one line, and one that the book has not asked for");
    }

    /** RLCraft has a painting below what a quest says, and BQ Tweaker cuts the text there. */
    @Test
    void aTextAroundAPictureFollowsToo() {
        String picture = "{Embed}TypeImage;rlcraft:boss.png{Embed}";
        StandIn.speak("A being of evil." + picture + "Slay it!", "악의 존재예요." + picture + "처치하세요!");
        game.run("for (String piece : QuestTranslation.translate(\"A being of evil." + picture + "Slay it!\").split(\"\\\\{Embed\\\\}\")) new PanelTextBox(null, piece, true);"
                + "new PanelButton(null, 1, \"\"); return null;");
        assertEquals("악의 존재예요. / TypeImage;rlcraft:boss.png / 처치하세요! / ", drawn());
        GameLanguage.use((Function<String, String>) key -> key);
        assertEquals("A being of evil. / TypeImage;rlcraft:boss.png / Slay it! / ", drawn());
    }

    @Test
    void aBoxThatGetsAnotherTextKeepsThat() {
        game.run("new PanelTextBox(null, QuestTranslation.translate(\"Stone Age\"), true).setText(\"12 : 30\"); new PanelButton(null, 1, \"\"); return null;");
        GameLanguage.use((Function<String, String>) key -> key);
        assertEquals("12 : 30 / ", drawn());
    }
}
