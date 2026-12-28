package gg.moru.mangchi.v1_12;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.text.Drawn;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** CraftTweaker with a script that says something about an item. */
class OldScriptsTest {
    private static final String CRAFTTWEAKER = "crafttweaker.mc1120.";

    @AfterEach
    void asEverywhereElse() {
        StandIn.likeMojang("1.20.1");
    }

    @Test
    void whatAScriptSaysIsTranslatedWhereItIsShown() {
        StandIn.likeForge("1.12.2");
        StandIn game = new StandIn(new OldScripts(), CRAFTTWEAKER + "formatting", CRAFTTWEAKER + "actions");
        game.add(CRAFTTWEAKER + "formatting.FormattedString", "private final String value; public FormattedString(String value) { this.value = value; }"
                + "public String getTooltipString() { return value; }");
        game.add(CRAFTTWEAKER + "actions.ActionSetTranslation", "public static final java.util.Map<String, String> ROWS = new java.util.HashMap<>();"
                + "private final String key; private final String text;"
                + "public ActionSetTranslation(String language, String key, String text) { this.key = key; this.text = text; } public void apply() { ROWS.put(key, text); }");
        StandIn.speak("Does not extend", "늘려 주지 않아요", "Iron Catalyst", "철 촉매");

        String line = made(game, "new FormattedString(\"Does not extend\").getTooltipString()");
        assertEquals("Does not extend", line, "a script that asks gets what it has said");
        assertEquals("늘려 주지 않아요", Drawn.text(line));
        assertEquals("minecraft:log", Drawn.text(made(game, "new FormattedString(\"minecraft:log\").getTooltipString()")));

        game.run("new ActionSetTranslation(null, \"tile.catalyst.name\", \"Iron Catalyst\").apply(); return null;");
        String name = made(game, "ActionSetTranslation.ROWS.get(\"tile.catalyst.name\")");
        assertEquals("Iron Catalyst", name);
        assertEquals("철 촉매", Drawn.text(name));
    }

    /** The string itself: a mark is on it, and not on another one that says the same. */
    private static String made(StandIn game, String code) {
        String place = OldScriptsTest.class.getName();
        game.run("System.getProperties().put(\"" + place + "\", " + code + "); return null;");
        return (String) System.getProperties().remove(place);
    }
}
