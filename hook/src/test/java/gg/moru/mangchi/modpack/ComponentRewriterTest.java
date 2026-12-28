package gg.moru.mangchi.modpack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import java.util.Collections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The game's readers with as much in them as makes a text; a component here is what it says. */
class ComponentRewriterTest {
    private static final String CHAT = "net.minecraft.network.chat.";
    private static final String COMPONENT = "public final String text; public Component(String text) { this.text = text; }"
            + "public static Component literal(String text) { return new Component(text); }"
            + "public static Component translatable(String key, String other) { return new Component(key); }";

    @AfterEach
    void nothingWentWrong() {
        StandIn.likeMojang("1.20.1");
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    @Test
    void whatIsReadByHandIsTheModpacksWhenItSaysTheSame() {
        StandIn game = new StandIn(new ComponentRewriter(), "com.google.gson", "net.minecraft.network.chat", "gg.moru.mangchi.text");
        game.add("com.google.gson.JsonElement", "public final String said; public JsonElement(String said) { this.said = said; }");
        game.add(CHAT + "Component", COMPONENT + "public static class Serializer {"
                + "public Component deserialize(JsonElement json) { return json.said.isEmpty() ? new Component(null) : Component.literal(json.said); }"
                + "public Component key(JsonElement json) { return Component.translatable(json.said, \"\"); }"
                + "public String serialize(Component component) { return component.text; } }");
        StandIn.speak("Welcome, trainer!", "어서 와요, 트레이너!", "Shop", "상점", "\u00A7bShop\u00A7r 24", "상점 24", "任务", "퀘스트", "欢迎来到商店", "상점에 어서 와요");
        assertEquals("어서 와요, 트레이너!", game.run("return Drawn.text(new Component.Serializer().deserialize(new JsonElement(\"Welcome, trainer!\")).text);"));
        assertEquals("Welcome", game.run("return Drawn.text(new Component.Serializer().deserialize(new JsonElement(\"Welcome\")).text);"));
        assertEquals("상점에 어서 와요", game.run("return Drawn.text(new Component.Serializer().deserialize(new JsonElement(\"欢迎来到商店\")).text);"));
        // A chest or an item somebody has given a name. The modpack has the word too, but nobody can tell.
        for (String name : new String[] {"Shop", "\u00A7bShop\u00A7r 24", "任务"}) {
            assertEquals(name, game.run("return Drawn.text(new Component.Serializer().deserialize(new JsonElement(\"" + name + "\")).text);"));
        }
        // What was made in another way, and what goes to the world or to a server.
        assertEquals("false", game.run("return Marks.has(Component.literal(\"Welcome, trainer!\").text);"));
        assertEquals("Welcome, trainer!", game.run(
                "var game = new Component.Serializer(); return game.serialize(game.deserialize(new JsonElement(\"Welcome, trainer!\")));"));
    }

    /** Until 1.20.4 a message goes to the player as JSON, and what is in it is somebody's name all the same. */
    @Test
    void aNameIsOneInAMessageToo() {
        StandIn game = new StandIn(new ComponentRewriter(), "com.google.gson", "net.minecraft.network.chat", "net.minecraft.network.chat.contents", "gg.moru.mangchi.text");
        game.add("com.google.gson.JsonElement", "public final String said; public JsonElement(String said) { this.said = said; }");
        game.add(CHAT + "contents.LiteralContents", "private final String text; public LiteralContents(String text) { this.text = text; } public String text() { return text; }");
        game.add(CHAT + "Component", "public final LiteralContents contents; public Component(String text) { contents = new LiteralContents(text); } public static Component literal(String text) { return new Component(text); }"
                + "public static class Serializer { public Component deserialize(JsonElement json) { return Component.literal(new String(json.said)); }"
                + "public JsonElement serialize(Component component) { return new JsonElement(component.contents.text()); } }");
        StandIn.speak("Silver Fang", "은빛 송곳니");
        String sent = "var game = new Component.Serializer(); return Drawn.text(game.deserialize(%s).contents.text());";
        assertEquals("은빛 송곳니", game.run(String.format(sent, "new JsonElement(\"Silver Fang\")")));
        assertEquals("Silver Fang", game.run(String.format(sent, "game.serialize(Component.literal(Marks.own(\"Silver Fang\")))")));
    }

    /** Until 1.18.2 a component is its text itself, and made by a constructor. */
    @Test
    void whatIsReadIntoATextOfItsOwnIsToo() {
        StandIn.likeMojang("1.18.2");
        StandIn game = new StandIn(new ComponentRewriter(), "com.google.gson", "net.minecraft.network.chat", "gg.moru.mangchi.text");
        game.add("com.google.gson.JsonElement", "public final String said; public JsonElement(String said) { this.said = said; }");
        game.add(CHAT + "TextComponent extends Component", "private final String text; public TextComponent(String text) { this.text = text; }"
                + "public String getText() { return text; }");
        game.add(CHAT + "Component", "public static class Serializer {"
                + "public TextComponent deserialize(JsonElement json) { return new TextComponent(json.said); }"
                + "public String serialize(Component component) { return ((TextComponent) component).getText(); } }");
        StandIn.speak("Welcome, trainer!", "어서 와요, 트레이너!");
        assertEquals("어서 와요, 트레이너!", game.run("return Drawn.text(new Component.Serializer().deserialize(new JsonElement(\"Welcome, trainer!\")).getText());"));
        assertEquals("false", game.run("return Marks.has(new TextComponent(\"Welcome, trainer!\").getText());"));
        assertEquals("Welcome, trainer!", game.run(
                "var game = new Component.Serializer(); return game.serialize(game.deserialize(new JsonElement(\"Welcome, trainer!\")));"));
    }

    @Test
    void whatIsReadByACodecIsToo() {
        StandIn.likeMojang("1.21.1");
        StandIn game = new StandIn(new ComponentRewriter(), "java.util.function", "net.minecraft.network.chat", "gg.moru.mangchi.text");
        game.add(CHAT + "Component", COMPONENT);
        game.add(CHAT + "ComponentSerialization", "public static final Function<String, Component> CODEC = make(Component::literal, c -> c.text);"
                + "private static Function<String, Component> make(Function<String, Component> read, Function<Component, String> write) { return read; }");
        StandIn.speak("North Station", "북역", "Shop", "상점");
        assertEquals("북역", game.run("return Drawn.text(ComponentSerialization.CODEC.apply(\"North Station\").text);"));
        assertEquals("South Station", game.run("return Drawn.text(ComponentSerialization.CODEC.apply(\"South Station\").text);"));
        assertEquals("Shop", game.run("return Drawn.text(ComponentSerialization.CODEC.apply(\"Shop\").text);"));
        assertEquals("false", game.run("return Marks.has(Component.literal(\"North Station\").text);"));
    }

    @Test
    void whatAServerSaysIsAModsWhenItSaysTheSame() {
        StandIn game = new StandIn(new ComponentRewriter(), "com.google.gson", "net.minecraft.network.chat", "gg.moru.mangchi.text");
        game.add("com.google.gson.JsonElement", "public final String said; public JsonElement(String said) { this.said = said; }");
        game.add(CHAT + "Component", COMPONENT + "public static class Serializer {"
                + "public static String shown(String json) { return Drawn.text(new Serializer().deserialize(new JsonElement(json)).text); }"
                + "public Component deserialize(JsonElement json) { return Component.literal(json.said); } }");
        StandIn.speakAs("mmorpg", "Bellows ropes not tied", "풀무의 줄이 묶이지 않았어요", "Stat points left: %s", "남은 능력치 점수: %s");
        assertEquals("풀무의 줄이 묶이지 않았어요", game.run("return Component.Serializer.shown(\"Bellows ropes not tied\");"));
        assertEquals("남은 능력치 점수: 12", game.run("return Component.Serializer.shown(\"Stat points left: 12\");"));
        assertEquals("Bellows rope not tied", game.run("return Component.Serializer.shown(\"Bellows rope not tied\");"));
    }

    /** Since 1.20.5 a player at the same computer gets what the game has written out too. */
    @Test
    void whatTheGameWritesOutAndReadsAgainIsStillTheSameText() {
        StandIn.likeMojang("1.21.1");
        StandIn game = new StandIn(new ComponentRewriter(), "java.util.function", "net.minecraft.network.chat",
                "net.minecraft.network.chat.contents", "com.mojang.serialization", "gg.moru.mangchi.text");
        game.add(CHAT + "Component", COMPONENT + "public String tryCollapseToString() { return text; }");
        game.add(CHAT + "ComponentSerialization", "public static final Function<String, Component> READ = Component::literal;"
                + "public static String write(Component component) { return component.tryCollapseToString(); }");
        game.add(CHAT + "contents.PlainTextContents", "private final String text; public PlainTextContents(String text) { this.text = text; }"
                + "public String text() { return text; } public static PlainTextContents create(String text) { return new PlainTextContents(text); }"
                + "public static final Function<PlainTextContents, String> WRITE = PlainTextContents::text;"
                + "public static final Function<String, PlainTextContents> READ = PlainTextContents::create;");
        game.add("com.mojang.serialization.DataResult", "public final Object value; public DataResult(Object value) { this.value = value; }");
        game.add(CHAT + "contents.TranslatableContents", "public static DataResult check(Object value) { return new DataResult(value); }");
        StandIn.speak("On", "켜짐", "Off", "꺼짐", "Slow", "느리게", "North Station", "북역");
        String again = " String sent = new String(said); return said == sent ? \"\" : Drawn.text(";
        // Before anybody has sent it, it may be the name of a chest.
        assertEquals("On", game.run("return Drawn.text(ComponentSerialization.READ.apply(\"On\").text);"));
        assertEquals("켜짐", game.run("String said = ComponentSerialization.write(new Component(Written.shown(\"On\")));"
                + again + "ComponentSerialization.READ.apply(sent).text);"));
        assertEquals("꺼짐", game.run("String said = PlainTextContents.WRITE.apply(new PlainTextContents(Written.shown(\"Off\")));"
                + again + "PlainTextContents.READ.apply(sent).text());"));
        assertEquals("느리게", game.run("String said = (String) TranslatableContents.check(Written.shown(\"Slow\")).value;"
                + again + "(String) TranslatableContents.check(sent).value);"));
        assertEquals("북역", game.run("return Drawn.text((String) TranslatableContents.check(\"North Station\").value);"));
        assertEquals("7", game.run("return TranslatableContents.check(7).value;"));
        // What nobody has marked goes out and comes in as it is.
        assertEquals("Fast", game.run("String said = ComponentSerialization.write(new Component(\"Fast\"));"
                + again + "ComponentSerialization.READ.apply(sent).text);"));
    }

    /** Since 1.20.3 the reader of JSON has the codec do it all. */
    @Test
    void whoAsksTheCodecNeedsNothing() {
        StandIn.likeMojang("1.21.1");
        StandIn game = new StandIn(new ComponentRewriter(), "java.util.function", "com.google.gson", "net.minecraft.network.chat");
        game.add("com.google.gson.JsonElement", "public final String said; public JsonElement(String said) { this.said = said; }");
        game.add(CHAT + "ComponentSerialization", "public static final Function<String, Component> CODEC = Component::literal;");
        game.add(CHAT + "Component", COMPONENT + "public static class Serializer {"
                + "public Component deserialize(JsonElement json) { return ComponentSerialization.CODEC.apply(json.said); } }");
        assertEquals("Shop", game.run("return new Component.Serializer().deserialize(new JsonElement(\"Shop\")).text;"));
    }
}
