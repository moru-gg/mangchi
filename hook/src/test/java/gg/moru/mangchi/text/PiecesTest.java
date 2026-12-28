package gg.moru.mangchi.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Origins;
import java.nio.file.Paths;
import java.util.Collections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;

/** A sentence of which a mod shows some words in another colour. */
class PiecesTest {
    private static final String CHAT = "net.minecraft.network.chat.";
    private static final String SHOWN = "return new net.minecraft.client.StringSplitter().shown(%s);";

    private StandIn game;

    @BeforeEach
    void start() {
        StandIn.likeMojang("1.20.1");
        ClassRewriter pieces = PiecesRewriter.start(new Game(Loader.FORGE, "1.20.1", Paths.get("."), StandIn.LOG));
        ClassRewriter own = new OwnRewriter();
        game = new StandIn(new ClassRewriter() {
            @Override
            public boolean wants(String type, byte[] bytes) {
                return pieces.wants(type, bytes) || own.wants(type, bytes);
            }

            @Override
            public boolean rewrite(ClassNode node, Origins origins) {
                return (pieces.wants(node.name, null) ? pieces : own).rewrite(node, origins);
            }
        }, "net.minecraft.network.chat", "net.minecraft.client", "gg.moru.mangchi.text", "java.util");
        game.add(CHAT + "Style", "public static final Style EMPTY = new Style(\"\"); public final String name; public Style(String name) { this.name = name; }"
                + "public boolean equals(Object other) { return other instanceof Style && ((Style) other).name.equals(name); }"
                + "public Style over(Style other) { return name.isEmpty() ? other : this; }");
        game.addInterface(CHAT + "FormattedText", "interface ContentConsumer<T> { Optional<T> accept(String text); }"
                + " interface StyledContentConsumer<T> { Optional<T> accept(Style style, String text); }"
                + " <T> Optional<T> visit(ContentConsumer<T> to); <T> Optional<T> visit(StyledContentConsumer<T> to, Style style);"
                + " static FormattedText of(String text) { return of(text, Style.EMPTY); }"
                + " static FormattedText of(String text, Style style) { return new Component(text, style); }"
                + " static FormattedText composite(List<? extends FormattedText> parts) { return new FormattedText() {"
                + "  public <T> Optional<T> visit(ContentConsumer<T> to) { for (FormattedText part : parts) { part.visit(to); } return Optional.empty(); }"
                + "  public <T> Optional<T> visit(StyledContentConsumer<T> to, Style above) { for (FormattedText part : parts) { part.visit(to, above); } return Optional.empty(); } }; }");
        game.add(CHAT + "Component implements FormattedText", "private final String text; private final Style style; private final List<Component> siblings = new ArrayList<>();"
                + "public Component(String text, Style style) { this.text = text; this.style = style; } public Component(String text, String style) { this(text, new Style(style)); }"
                + "public Component with(String text, String style) { siblings.add(new Component(text, style)); return this; } public List<Component> getSiblings() { return siblings; }"
                + "public <T> Optional<T> visit(ContentConsumer<T> to) { Optional<T> end = to.accept(text); for (Component part : siblings) { if (end.isPresent()) return end; end = part.visit(to); } return end; }"
                + "public <T> Optional<T> visit(StyledContentConsumer<T> to, Style above) { Style own = style.over(above); Optional<T> end = to.accept(own, Drawn.text(text));"
                + " for (Component part : siblings) { if (end.isPresent()) return end; end = part.visit(to, own); } return end; }");
        game.add("net.minecraft.client.StringSplitter", "public String shown(FormattedText text) { StringBuilder all = new StringBuilder();"
                + " text.visit((style, part) -> { all.append('<').append(style.name).append('>').append(part); return Optional.empty(); }, Style.EMPTY); return all.toString(); }");
        StandIn.speak("Press F to pay respects", "F 키로 조의를 표하세요", "Danger: the bridge is out", "위험: 다리가 끊겼어요", "to pay respects", "조의");
    }

    @AfterEach
    void nothingWentWrong() {
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    /** Not every server has the game's own text around what its players say. */
    @Test
    void whatAPlayerSaysStaysInTheChat() {
        Chat.start(StandIn.LOG);
        game.add("com.mojang.authlib.GameProfile", "public String getName() { return \"Steve\"; }");
        game.add("net.minecraft.client.multiplayer.PlayerInfo", "public com.mojang.authlib.GameProfile getProfile() { return new com.mojang.authlib.GameProfile(); }");
        game.add("net.minecraft.client.multiplayer.ClientPacketListener", "public Collection<PlayerInfo> getOnlinePlayers() { return Collections.singletonList(new PlayerInfo()); }");
        game.add("net.minecraft.client.Minecraft", "public static Minecraft getInstance() { return new Minecraft(); } public net.minecraft.client.multiplayer.ClientPacketListener getConnection() { return new net.minecraft.client.multiplayer.ClientPacketListener(); }");
        game.add("net.minecraft.client.gui.Font", "");
        game.add("net.minecraft.client.gui.components.ComponentRenderUtils", "public static List<String> wrapComponents(FormattedText text, int width, net.minecraft.client.gui.Font font) {"
                + " return Collections.singletonList(new StringSplitter().shown(text)); }");
        // There is no chat before the first text.
        assertEquals("<>조의", shown("new Component(\"to pay respects\", \"\")"));
        String chat = "return net.minecraft.client.gui.components.ComponentRenderUtils.wrapComponents(new Component(\"%s\", \"\").with(\"to pay respects\", \"\"), 9, null).get(0);";
        assertEquals("<>[VIP] Steve: <>to pay respects", game.run(String.format(chat, "[VIP] Steve: ")));
        assertEquals("<>Tip: <>조의", game.run(String.format(chat, "Tip: ")));
        assertEquals("<>Steve has begun <>조의", game.run(String.format(chat, "Steve has begun ")));
        assertEquals("<>조의", shown("new Component(\"to pay respects\", \"\")"), "what comes after it");
    }

    private String shown(String text) {
        return game.run(String.format(SHOWN, text));
    }

    @Test
    void theWholeIsTranslatedAndItsWordsKeepTheirStyle() {
        String press = "new Component(\"Press \", \"\").with(\"F\", \"%s\").with(\" to pay respects\", \"\")";
        assertEquals("<gold>F<> 키로 조의를 표하세요", shown(String.format(press, "gold")));
        assertEquals("<gold>F<> 키로 조의를 표하세요", shown(String.format(press, "gold")), "the second time");
        assertEquals("<red>F<> 키로 조의를 표하세요", shown(String.format(press, "red")));
        assertEquals("<red>위험:<gray> 다리가 끊겼어요", shown("new Component(\"\", \"\").with(\"Danger:\", \"red\").with(\" the bridge is out\", \"gray\")"));
        // Of one that is around them all.
        assertEquals("<gray>F 키로 조의를 표하세요", shown("new Component(\"\", \"gray\").with(\"Press F \", \"\").with(\"to pay respects\", \"\")"));
    }

    @Test
    void whatIsNotKnownAsAWholeStaysInItsPieces() {
        assertEquals("<>Press <gold>G<> 조의", shown("new Component(\"Press \", \"\").with(\"G\", \"gold\").with(\" to pay respects\", \"\")"));
        assertEquals("<>공격력 <gold>+4", shown("new Component(\"공격력 \", \"\").with(\"+4\", \"gold\")"));
        assertEquals("<gold>F", shown("new Component(\"F\", \"gold\")"));
        assertEquals("<gold>F<>, F", shown("FormattedText.composite(Arrays.asList(new Component(\"F\", \"gold\"), new Component(\", F\", \"\")))"));
    }

    /** Whoever shows a name puts it behind an empty text, or behind the colour of a team. */
    @Test
    void whatSomebodyHasCalledSomethingIsNoPieceOfATextOfTheModpacks() {
        String own = "new Component(\"\", \"\").with(Marks.own(\"%s\"), \"\").with(\"%s\", \"gold\")";
        assertEquals("<><>to pay respects<gold>", shown(String.format(own, "to pay respects", "")));
        assertEquals("<><>Press F <gold>to pay respects", shown(String.format(own, "Press F ", "to pay respects").replace("with(\"to", "with(Marks.own(\"to").replace("\", \"gold", "\"), \"gold")));
        Drawn.done();
        assertEquals("<>조의", shown("new Component(\"to pay respects\", \"\")"));
    }

    @Test
    void whatSomebodyWritesStaysAsItIs() {
        String press = "new Component(\"Press \", \"\").with(\"F\", \"\").with(\" to pay respects\", \"\")";
        Drawn.own();
        assertEquals("<>Press <>F<> to pay respects", shown(press));
        Drawn.ownEnds();
        assertEquals("<>F 키로 조의를 표하세요", shown(press));
    }
}
