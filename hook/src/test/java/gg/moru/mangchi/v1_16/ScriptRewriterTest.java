package gg.moru.mangchi.v1_16;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.SourceHash;
import gg.moru.mangchi.text.GameLanguage;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ScriptRewriterTest {
    private static final String MOD = "dev.latvian.kubejs.";

    private StandIn kubejs;

    @BeforeEach
    void open() {
        StandIn.likeForge("1.16.5");
        kubejs = new StandIn(new ScriptRewriter(), "net.minecraft.util.text", "gg.moru.mangchi.text");
        kubejs.add("net.minecraft.util.text.StringTextComponent", "public final String text;"
                + "public StringTextComponent(String text) { this.text = text; } public String toString() { return Drawn.text(text); }");
        kubejs.add(MOD + "text.TextString", "public final String string; public TextString(Object text) { string = String.valueOf(text); }"
                + "public Object rawComponent() { return new StringTextComponent(string); }");
    }

    @AfterEach
    void asEverywhereElse() {
        StandIn.likeMojang("1.20.1");
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    @Test
    void aTextOfAScriptFollowsTheLanguage() {
        String tip = "new " + MOD + "text.TextString(\"Found in the End\")";
        StandIn.speak("Found in the End", "엔드에 있어요");
        assertEquals("엔드에 있어요", kubejs.run("return " + tip + ".rawComponent();"));
        // The script itself, and what is saved and sent, has what was written.
        assertEquals("Found in the End", kubejs.run("return ((StringTextComponent) " + tip + ".rawComponent()).text;"));
    }

    @Test
    void namesFromScriptsAreRowsOfTheLanguage() {
        gg.moru.mangchi.modpack.ScriptRewriter.start();
        kubejs.add("com.google.gson.JsonObject", "public String all = \"\";"
                + "public void addProperty(String key, String value) { all += key + \"=\" + value; }");
        kubejs.add(MOD + "client.KubeJSClientResourcePack", "public static String made() {"
                + " com.google.gson.JsonObject lang = new com.google.gson.JsonObject();"
                + " lang.addProperty(\"item.kubejs.medal\", \"Blank Mark\"); return lang.all; }");
        assertEquals("item.kubejs.medal=Blank Mark", kubejs.run("return " + MOD + "client.KubeJSClientResourcePack.made();"));
        Map<String, String> rows = new HashMap<>();
        rows.put("item.kubejs.medal", "Blank Mark");
        rows.put("moru.shown." + SourceHash.hex("Blank Mark"), "빈 증표");
        assertEquals("빈 증표", GameLanguage.read(rows).get("item.kubejs.medal"));
    }
}
