package gg.moru.mangchi.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.NameStyle;
import gg.moru.mangchi.modpack.QuestText;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class EnglishNamesTest {
    private static final String CHAT = "net.minecraft.network.chat.";
    private static final String LANGUAGE = "net.minecraft.client.resources.language.ClientLanguage";

    /** As on Forge, and texts say in Korean what they are given. */
    private static StandIn game() {
        StandIn.likeForge();
        StandIn game = new StandIn(new ItemRewriter(), "net.minecraft", "net.minecraft.network.chat",
                "net.minecraft.network.chat.contents", "net.minecraft.world.item", "java.util");
        game.add("net.minecraft.ChatFormatting", "public final char code; ChatFormatting(char code) { this.code = code; }"
                + "public static ChatFormatting m_126645_(char code) { return new ChatFormatting(code); }");
        game.add(CHAT + "Component", "final Object contents; final String shown; final List<Component> more; String color = \"\";"
                + "public Component(Object contents, String shown, Component... more) {"
                + " this.contents = contents; this.shown = shown; this.more = Arrays.asList(more); }"
                + "public Object m_214077_() { return contents; } public List<Component> m_7360_() { return more; }"
                + "public Object m_7532_() { return this; }"
                + "public static MutableComponent m_237113_(String text) { return new MutableComponent(text); }"
                + "public String getString() { String all = shown; for (Component part : more) all += part.getString(); return all; }"
                + "public String toString() { return color + getString(); }");
        game.add(CHAT + "MutableComponent extends Component", "public MutableComponent(String text) { super(text, text); }"
                + "public MutableComponent m_130940_(ChatFormatting format) { color = \"§\" + format.code; return this; }");
        game.add(CHAT + "contents.TranslatableContents", "final String key; final Object[] values;"
                + "public TranslatableContents(String key, Object... values) { this.key = key; this.values = values; }"
                + "public String m_237508_() { return key; } public Object[] m_237523_() { return values; }");
        game.add("net.minecraft.world.item.ItemStack", "private final Component name; public ItemStack(Component name) { this.name = name; }"
                + "public List<Component> m_41651_(Object player, Object flag) { return Arrays.asList(name, new Component(\"\", \"내구도\")); }");
        game.add(LANGUAGE + " implements java.util.function.Function<String, String>",
                "public static ClientLanguage loadFrom(Object files, List<String> codes, boolean rightToLeft) { return new ClientLanguage(); }"
                + "public String apply(String key) { return key.equals(\"item.sword\") ? \"Iron Sword\""
                + " : key.equals(\"item.box\") ? \"%2$s of %1$s, 100%%\" : null; }");
        return game;
    }

    private static String told(StandIn game, String name) {
        return game.run("return new ItemStack(" + name + ").m_41651_(null, null);");
    }

    @Test
    void anItemHasItsEnglishNameBelowTheOther() throws Exception {
        StandIn game = game();
        String sword = "new Component(new TranslatableContents(\"item.sword\"), \"철 검\")";
        assertEquals("[철 검, 내구도]", told(game, sword), "nobody has asked for it");

        EnglishNames.show(NameStyle.BELOW, StandIn.LOG);
        read(game);
        assertEquals("[철 검, §7Iron Sword, 내구도]", told(game, sword));
        assertEquals("[철 검 3개, 100% (새것), §73 of Iron Sword, 100% (새것), 내구도]",
                told(game, "new Component(new TranslatableContents(\"item.box\", " + sword + ", 3), \"철 검 3개, 100%\", new Component(\"\", \" (새것)\"))"));
        assertEquals("[엑스칼리버, 내구도]", told(game, "new Component(\"\", \"엑스칼리버\")"), "somebody has named it");

        EnglishNames.show(NameStyle.ALONE, StandIn.LOG);
        assertEquals("[철 검, 내구도]", told(game, sword));
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    /** Until 1.18.2 a component is its text or its key itself. */
    @Test
    void anItemHasItWhereThereAreNoContentsToo() throws Exception {
        StandIn.likeForge("1.18.2");
        StandIn game = new StandIn(new ItemRewriter(), "net.minecraft", "net.minecraft.network.chat", "net.minecraft.world.item", "java.util");
        game.add("net.minecraft.ChatFormatting", "public final char code; ChatFormatting(char code) { this.code = code; }"
                + "public static ChatFormatting m_126645_(char code) { return new ChatFormatting(code); }");
        game.add(CHAT + "Component", "final String shown; String color = \"\"; public Component(String shown) { this.shown = shown; }"
                + "public List<Component> m_7360_() { return Collections.emptyList(); } public String getString() { return shown; }"
                + "public Object m_7532_() { return this; }"
                + "public String toString() { return color + shown; }");
        game.add(CHAT + "TextComponent extends Component", "public TextComponent(String text) { super(text); }"
                + "public TextComponent m_130940_(ChatFormatting format) { color = \"§\" + format.code; return this; }");
        game.add(CHAT + "TranslatableComponent extends Component", "final String key;"
                + "public TranslatableComponent(String key, String shown) { super(shown); this.key = key; }"
                + "public String m_131328_() { return key; } public Object[] m_131329_() { return new Object[0]; }");
        game.add("net.minecraft.world.item.ItemStack", "private final Component name; public ItemStack(Component name) { this.name = name; }"
                + "public List<Component> m_41651_(Object player, Object flag) { return Arrays.asList(name); }");
        game.add(LANGUAGE + " implements java.util.function.Function<String, String>",
                "public static ClientLanguage loadFrom(Object files, List<String> codes, boolean rightToLeft) { return new ClientLanguage(); }"
                + "public String apply(String key) { return key.equals(\"item.sword\") ? \"Iron Sword\" : null; }");
        String sword = "new TranslatableComponent(\"item.sword\", \"철 검\")";
        assertEquals("[철 검]", told(game, sword), "nobody has asked for it");
        EnglishNames.show(NameStyle.BELOW, StandIn.LOG);
        read(game);
        assertEquals("[철 검, §7Iron Sword]", told(game, sword));
        assertEquals("[엑스칼리버]", told(game, "new TextComponent(\"엑스칼리버\")"));
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    /** Some modpacks have the lines of their quests in language files, where nobody sees whose they are. */
    @Test
    void aQuestIsInEnglishWhileNobodyWantsQuestsTranslated() throws Exception {
        StandIn game = game();
        game.run("return null;");
        read(game);
        QuestText.show(false);
        try {
            assertEquals("Find the Iron Sword! {@pagebreak}", QuestText.shown("Find the {item.sword}! {@pagebreak}"));
            assertEquals("{unknown.key}", QuestText.shown("{unknown.key}"));
        } finally {
            QuestText.show(true);
        }
        assertEquals("Find the {item.sword}!", QuestText.shown("Find the {item.sword}!"), "FTB Quests asks the game for that");
    }

    static void read(StandIn game) throws Exception {
        MethodHandle reading = MethodHandles.publicLookup().unreflect(
                game.loadClass(LANGUAGE).getMethod("loadFrom", Object.class, List.class, boolean.class));
        LanguageFiles.load(reading.asSpreader(Object[].class, 3).asType(MethodType.methodType(Object.class, Object[].class)),
                new Object[] {null, Arrays.asList("en_us", "ko_kr"), false});
        English.want(true, StandIn.LOG);
        for (int i = 0; i < 1000 && English.text("item.sword") == null; i++) {
            Thread.sleep(10);
        }
    }

    @AfterEach
    void nobodyWantsIt() {
        EnglishNames.show(NameStyle.ALONE, StandIn.LOG);
        English.want(false, StandIn.LOG);
    }
}
