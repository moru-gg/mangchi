package gg.moru.mangchi.modpack;

import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.SourceHash;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.text.GameLanguage;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ScriptRewriterTest {
    private static final String MOD = "dev.latvian.mods.kubejs.";

    private static ClassRewriter rewriter(String version) {
        StandIn.likeMojang(version);
        return ScriptRewriter.start();
    }

    @AfterEach
    void nothingWentWrong() {
        StandIn.likeMojang("1.20.1");
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    @ParameterizedTest
    @CsvSource({"1.20.1, bindings", "1.21.1, plugin.builtin.wrapper"})
    void aTextOfAScriptFollowsTheLanguage(String version, String place) {
        StandIn kubejs = new StandIn(rewriter(version), MOD + place, "gg.moru.mangchi.text");
        kubejs.add(MOD + place + ".TextWrapper", "public static Object ofString(String s) { return s.isEmpty() ? \"\" : s; }"
                + "public static Object literal(String s) { return s; } public static Object translate(String key) { return key; }");
        kubejs.add(MOD + place + ".Shown", "public static String by(Object text) { return Drawn.text((String) text); }"
                + "public static final Object TIP = TextWrapper.ofString(\"Found in the End\");");
        StandIn.speak("Found in the End", "엔드에 있어요", "white", "하양");
        assertEquals("엔드에 있어요", kubejs.run("return Shown.by(Shown.TIP);"));
        assertEquals("하양", kubejs.run("return Shown.by(TextWrapper.literal(\"white\"));"));
        assertEquals("white", kubejs.run("return Shown.by(TextWrapper.translate(\"white\"));"));
        // The script itself has what it wrote, and so does what is saved and sent.
        assertEquals("true", kubejs.run("return Shown.TIP.equals(\"Found in the End\");"));
        StandIn.speak("Found in the End", "엔드에서 나와요");
        assertEquals("엔드에서 나와요", kubejs.run("return Shown.by(Shown.TIP);"));
    }

    @ParameterizedTest
    @CsvSource({"1.20.1, LangEventJS", "1.21.1, LangKubeEvent"})
    void namesFromScriptsAreRowsOfTheLanguage(String version, String type) {
        StandIn kubejs = new StandIn(rewriter(version), MOD + "client");
        kubejs.add(MOD + "client." + type, "private final String lang; public " + type + "(String lang) { this.lang = lang; }"
                + "public void add(String namespace, String key, String value) {}"
                + "public void add(String key, String value) { add(\"minecraft\", key, value); }");
        kubejs.run("var english = new " + type + "(\"en_us\"); english.add(\"kubejs\", \"block.kubejs.soil\", \"Magical Soil\");"
                + "english.add(\"block.kubejs.named\", \"Magical Soil\"); new " + type + "(\"ja_jp\").add(\"block.kubejs.soil\", \"Soil\");"
                + "return null;");
        Map<String, String> rows = new HashMap<>();
        rows.put("block.kubejs.soil", "Magical Soil");
        rows.put("block.kubejs.named", "모드팩이 지은 이름");
        rows.put("block.other.soil", "Magical Soil");
        assertEquals("Magical Soil", GameLanguage.read(rows).get("block.kubejs.soil"));
        rows.put("moru.shown." + SourceHash.hex("Magical Soil"), "마법의 흙");
        Map<?, ?> language = GameLanguage.read(rows);
        assertEquals("마법의 흙", language.get("block.kubejs.soil"));
        assertEquals("모드팩이 지은 이름", language.get("block.kubejs.named"));
        assertEquals("Magical Soil", language.get("block.other.soil"));
        rows.put("moru.off", "off");
        assertEquals("Magical Soil", GameLanguage.read(rows).get("block.kubejs.soil"));
    }
}
