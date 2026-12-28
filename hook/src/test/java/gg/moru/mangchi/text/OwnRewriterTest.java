package gg.moru.mangchi.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertSame;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.SourceHash;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What people write themselves stays as it is, and may say the same as a quest. */
class OwnRewriterTest {
    private static final String FONT = "public String last; public int width(String text) { last = Drawn.text(text); return last.length(); }";

    @BeforeEach
    void start() {
        StandIn.likeMojang("1.20.1");
        StandIn.speak("Iron Farm", "철 농장", "Good luck out there", "행운을 빌어요", "Welcome, %player%, to the pack", "%player%님, 어서 오세요");
        Drawn.done();
    }

    @AfterEach
    void nothingWentWrong() {
        StandIn.likeMojang("1.20.1");
        assertEquals(Collections.emptyList(), StandIn.warnings());
        assertEquals("철 농장", Drawn.text(new String("Iron Farm")), "what comes after it");
    }

    private static StandIn game() {
        StandIn game = new StandIn(new OwnRewriter(), "net.minecraft.client.gui", "gg.moru.mangchi.text", "java.util", "java.util.function");
        game.add("net.minecraft.client.gui.Font", FONT);
        return game;
    }

    @Test
    void aBoxShowsWhatIsTyped() {
        StandIn game = game();
        String box = "public String value; private final Font font = new Font(); public Runnable listener = () -> { };"
                + "public String render(boolean isNarrow) { if (isNarrow) { font.width(value.substring(0, 1)); return font.last; } font.width(value); return font.last; }"
                + "public void type(char letter, int more) { value += letter; listener.run(); }";
        game.add("net.minecraft.client.gui.components.EditBox", box);
        // A mod that draws its own; and one that is only called the same, and shows a text of the modpack.
        game.add("dev.example.ui.SearchBox", box);
        game.add("dev.example.ui.TextBoxPanel", box.replace("char letter", "String letter"));
        String typed = "%s box = new %s(); box.value = new String(\"Iron Farm\"); return box.render(false);";
        assertEquals("Iron Farm", game.run(typed.replace("%s", "net.minecraft.client.gui.components.EditBox")));
        assertEquals("Iron Farm", game.run(typed.replace("%s", "dev.example.ui.SearchBox")));
        assertEquals("철 농장", game.run(typed.replace("%s", "dev.example.ui.TextBoxPanel")));
        // Who hears of a letter shows something of his own.
        assertEquals("철 농장", game.run("var box = new net.minecraft.client.gui.components.EditBox(); box.value = \"\"; String[] said = {null};"
                + " box.listener = () -> said[0] = Drawn.text(new String(\"Iron Farm\")); box.type('a', 0); return said[0];"));
    }

    @Test
    void aSignAWorldAndAPlaceOnTheMapHaveTheNameTheyWereGiven() {
        StandIn game = game();
        String named = "public String render(String name) { Supplier<String> later = () -> { Font font = new Font(); font.width(name); return font.last; }; return later.get(); }";
        for (String type : new String[] {
            "net.minecraft.client.renderer.blockentity.SignRenderer", "net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen",
            "xaero.hud.minimap.waypoint.render.world.WaypointWorldRenderer", "journeymap.client.render.draw.DrawWayPointStep",
        }) {
            game.add(type, named);
            assertEquals("Iron Farm", game.run("return new " + type + "().render(new String(\"Iron Farm\"));"), type);
        }
        game.add("dev.example.ui.Overview", named);
        assertEquals("철 농장", game.run("return new dev.example.ui.Overview().render(new String(\"Iron Farm\"));"));
    }

    /** The game has a key for what is around a message, whoever has written that. */
    @Test
    void aMessageStaysAsItWasSaid() {
        StandIn game = game();
        game.add("net.minecraft.network.chat.contents.TranslatableContents", "private final String key; private final String text;"
                + "public TranslatableContents(String key, String text) { this.key = key; this.text = text; } public String getKey() { return key; }"
                + "public Optional<String> visit(Function<String, Optional<String>> to, Object style) { return to.apply(Drawn.text(text)); }");
        String said = "return new net.minecraft.network.chat.contents.TranslatableContents(\"%s\", %s).visit(Optional::of, null).get();";
        String luck = "new String(\"Good luck out there\")";
        for (String key : new String[] {"chat.type.text", "chat.type.emote", "chat.type.team.text", "chat.type.announcement", "commands.message.display.incoming"}) {
            assertEquals("Good luck out there", game.run(String.format(said, key, luck)), key);
            // The game has read it as it reads everything that a server sends.
            assertEquals("Good luck out there", game.run(String.format(said, key, "Written.read(" + luck + ")")), key);
        }
        for (String key : new String[] {"chat.type.advancement.task", "item.example.lucky_coin", "chat.type.admin"}) {
            assertEquals("행운을 빌어요", game.run(String.format(said, key, luck)), key);
        }
    }

    /** Something is made of each message, and that must not tell of the message itself that it is ours. */
    @Test
    void aTextThatIsLookedAtIsNotOursForThat() throws Exception {
        String typed = new String("Iron Farm");
        String louder = Written.toUpperCase(typed);
        assertEquals("철 농장", Drawn.text(typed));
        assertEquals("철 농장", Drawn.text(louder));
        Drawn.own();
        assertEquals("Iron Farm", Drawn.text(typed));
        assertEquals("IRON FARM", Drawn.text(louder));
        Drawn.ownEnds();
        Drawn.said("chat.type.text");
        assertEquals("Iron Farm", Drawn.text(typed));
        Drawn.saidEnds();
        String[] elsewhere = new String[1];
        Thread server = new Thread(() -> elsewhere[0] = Drawn.text(typed));
        server.start();
        server.join();
        assertEquals("Iron Farm", elsewhere[0]);
    }

    @Test
    void whoSaysSomethingHasHisNameInFront() {
        for (String said : new String[] {"<Steve> Iron Farm", "Steve: Iron Farm", "[VIP] \u00a7aSteve\u00a7r \u00bb Iron Farm", "[Build] [Steve] > Iron Farm"}) {
            assertTrue(Chat.isBy("Steve", said), said);
        }
        for (String other : new String[] {"Steve has made the advancement [Iron Farm]", "Tip: Iron Farm", "Steven: Iron Farm", "Good luck, Steve!", "Steve:"}) {
            assertFalse(Chat.isBy("Steve", other), other);
        }
    }

    /** One word that the modpack gives to an item may be the name of a chest as well, and there it is one. */
    @Test
    void oneWordOfTheModpacksIsNoNameOfABox() {
        Map<String, String> rows = new HashMap<>();
        String hash = SourceHash.hex("Excalibur");
        rows.put("moru.shown." + hash, "엑스칼리버");
        rows.put("moru.word." + hash, "엑스칼리버");
        rows.put("moru.shown." + SourceHash.hex("Shop"), "상점");
        rows.put("moru.shown." + SourceHash.hex("Iron Farm"), "철 농장");
        GameLanguage.read(rows);
        GameLanguage.use((Function<String, String>) rows::get);
        assertEquals("엑스칼리버", Drawn.text(Written.read(new String("Excalibur"))));
        assertEquals("Shop", Drawn.text(Written.read(new String("Shop"))));
        assertEquals("Excalibur", Drawn.text(new String("Excalibur")));
        StandIn game = game();
        game.add("net.minecraft.client.gui.screens.inventory.AbstractContainerScreen",
                "public String shown; public void renderLabels(String title, int x, int y) { shown = Drawn.text(title); }"
                + "public String button(String text) { return Drawn.text(text); }");
        String screen = "var screen = new net.minecraft.client.gui.screens.inventory.AbstractContainerScreen(); screen.renderLabels(Written.read(new String(\"%s\")), 0, 0); return screen.shown;";
        assertEquals("Excalibur", game.run(String.format(screen, "Excalibur")));
        assertEquals("철 농장", game.run(String.format(screen, "Iron Farm")));
        assertEquals("철 농장", game.run("return new net.minecraft.client.gui.screens.inventory.AbstractContainerScreen().button(new String(\"Iron Farm\"));"));
    }

    /** Nobody can tell the two of them apart on an item, so what he has written himself is his from then on. */
    @Test
    void whatThePlayerCallsSomethingIsHis() {
        List<String> kept = new ArrayList<>();
        Named.start(Collections.emptyList(), kept::addAll);
        StandIn game = game();
        game.add("net.minecraft.world.inventory.AnvilMenu", "public String name; public boolean setItemName(String name) { this.name = name; return true; }");
        String text = Written.read(new String("Iron Farm"));
        assertEquals("철 농장", Drawn.text(text));
        game.run("return new net.minecraft.world.inventory.AnvilMenu().setItemName(\"My sword\");");
        assertEquals("철 농장", Drawn.text(text));
        game.run("return new net.minecraft.world.inventory.AnvilMenu().setItemName(\"Iron Farm\");");
        assertEquals("Iron Farm", Drawn.text(text));
        assertEquals("Iron Farm", Drawn.text(new String("Iron Farm")));
        assertEquals("Iron Farm", Drawn.text(Written.read(new String("Iron Farm"))));
        assertEquals("철 농장", Drawn.shown("Iron Farm"), "a quest is still one");
        assertEquals(Collections.singletonList(SourceHash.hex("Iron Farm")), kept);
        Named.start(Collections.emptyList(), hashes -> {});
        GameLanguage.useAgain();
    }

    /** A mod may have the same words in its code. Those of the mod stay translated, and what the player calls his item does not. */
    @Test
    void soIsWhatAModSaysAsWell() {
        Named.start(Collections.emptyList(), hashes -> {});
        StandIn.speakAs("mod", "Back to Base", "기지로 돌아가기", "Portal to %s", "%s(으)로 가는 문");
        StandIn game = game();
        game.add("net.minecraft.world.inventory.AnvilMenu", "public boolean setItemName(String name) { return true; }");
        String name = Written.read(new String("Back to Base"));
        String filled = Written.read(new String("Portal to Mars"));
        assertEquals("기지로 돌아가기", Drawn.text(name));
        assertEquals("Mars(으)로 가는 문", Drawn.text(filled));
        game.run("var anvil = new net.minecraft.world.inventory.AnvilMenu(); anvil.setItemName(\"Portal to Mars\"); return \"\" + anvil.setItemName(\"Back to Base\");");
        assertEquals("Back to Base", Drawn.text(name));
        assertEquals("Back to Base", Drawn.text(Written.read(new String("Back to Base"))));
        assertEquals("Portal to Mars", Drawn.text(filled));
        assertEquals("기지로 돌아가기", Drawn.text(Written.of("mod", "Back to Base")), "the mod's own");
        Named.start(Collections.emptyList(), hashes -> {});
        start();
    }

    /** All of it is his, though a part of it may be a text of the modpack. */
    @Test
    void aNameWithATextOfTheModpackInItIsHisToo() {
        Named.start(Collections.emptyList(), hashes -> {});
        assertEquals("철 농장 - old", Drawn.text(new String("Iron Farm - old")));
        Named.give("Iron Farm - old");
        assertEquals("Iron Farm - old", Drawn.text(new String("Iron Farm - old")));
        assertEquals("철 농장", Drawn.text(new String("Iron Farm")));
        Named.start(Collections.emptyList(), hashes -> {});
        GameLanguage.useAgain();
    }

    @Test
    void soIsABookThatHeHasSigned() {
        Named.start(Collections.emptyList(), hashes -> {});
        StandIn game = game();
        game.add("net.minecraft.network.protocol.game.ServerboundEditBookPacket",
                "public final int pages; public ServerboundEditBookPacket(int slot, List<String> pages, Optional<String> title) { this.pages = pages.size(); }");
        game.run("return \"\" + new net.minecraft.network.protocol.game.ServerboundEditBookPacket(0, List.of(\"Iron Farm\"), Optional.of(\"Good luck out there\")).pages;");
        assertEquals("Iron Farm", Drawn.text(Written.read(new String("Iron Farm"))));
        assertEquals("Good luck out there", Drawn.text(new String("Good luck out there")));
        // One that is only kept has no title.
        game.run("return \"\" + new net.minecraft.network.protocol.game.ServerboundEditBookPacket(0, List.of(\"\"), Optional.empty()).pages;");
        Named.start(Collections.emptyList(), hashes -> {});
        GameLanguage.useAgain();
    }

    /** The game cuts a page into lines before it draws it, and each may say the same as a text of the modpack. */
    @Test
    void soIsEachLineOfABookAndOfASign() {
        Named.start(Collections.emptyList(), hashes -> {});
        Named.give(Arrays.asList("Options...\nIron Farm", "Nothing of anybody's"));
        assertEquals("Iron Farm", Drawn.text(new String("Iron Farm")));
        assertEquals("행운을 빌어요", Drawn.text(new String("Good luck out there")));
        Named.start(Collections.emptyList(), hashes -> {});
        GameLanguage.useAgain();
    }

    /** There the book goes to the server as a whole, so only its screen can be asked what is in it. */
    @Test
    void soIsABookFromBefore117() {
        for (String version : new String[] {"1.16.5", "1.12.2"}) {
            StandIn.likeMojang(version);
            Named.start(Collections.emptyList(), hashes -> {});
            GameLanguage.useAgain();
            boolean isOld = version.equals("1.12.2");
            StandIn game = game();
            game.add("net.minecraft.nbt.NBTTagList", "private final List<String> all; public NBTTagList(String... all) { this.all = Arrays.asList(all); } public int func_74745_c() { return all.size(); } public String func_150307_f(int place) { return all.get(place); }");
            game.add("net.minecraft.client.gui.FontRenderer", FONT);
            String type = isOld ? "net.minecraft.client.gui.GuiScreenBook" : "net.minecraft.client.gui.screens.inventory.BookEditScreen";
            game.add(type, isOld
                    ? "public net.minecraft.nbt.NBTTagList field_146483_y = new net.minecraft.nbt.NBTTagList(\"One\\nIron Farm\"); public String field_146482_z = \"Good luck out there \"; public boolean field_146475_i = true; public String last;"
                    + "public void func_146462_a(boolean isSigned) { last = field_146482_z; } public void func_73863_a(int x, int y, float part) { last = Drawn.text(new String(\"Iron Farm\")); }"
                    : "public List<String> pages = List.of(\"One\\nIron Farm\"); public String title = \"Good luck out there \"; public String last; public void saveChanges(boolean isSigned) { last = title; } public void render(Font font) { font.width(title); }");
            if (isOld) {
                // The same screen shows the modpack's books, which nobody writes.
                String shown = "var screen = new " + type + "(); screen.field_146475_i = %s; screen.func_73863_a(0, 0, 0); return screen.last;";
                assertEquals("Iron Farm", game.run(String.format(shown, "true")));
                assertEquals("철 농장", game.run(String.format(shown, "false")));
            }
            assertEquals("철 농장", Drawn.text(new String("Iron Farm")));
            game.run("new " + type + "()." + (isOld ? "func_146462_a" : "saveChanges") + "(true); return \"\";");
            assertEquals("Iron Farm", Drawn.text(new String("Iron Farm")), version);
            assertEquals("Good luck out there", Drawn.text(new String("Good luck out there")), version);
        }
        Named.start(Collections.emptyList(), hashes -> {});
        GameLanguage.useAgain();
    }

    @Test
    void soIsASignIn112() {
        StandIn.likeMojang("1.12.2");
        Named.start(Collections.emptyList(), hashes -> {});
        StandIn game = game();
        game.add("net.minecraft.util.text.ITextComponent", "");
        game.add("net.minecraft.util.text.TextComponentString extends ITextComponent", "private final String text; public TextComponentString(String text) { this.text = text; }");
        game.add("net.minecraft.network.play.client.CPacketUpdateSign", "public final int lines; public CPacketUpdateSign() { lines = 0; } public CPacketUpdateSign(Object place, net.minecraft.util.text.ITextComponent[] lines) { this.lines = lines.length; }");
        game.run("return \"\" + new net.minecraft.network.play.client.CPacketUpdateSign(null, new net.minecraft.util.text.ITextComponent[] {new net.minecraft.util.text.TextComponentString(\"Iron Farm\"), new net.minecraft.util.text.TextComponentString(\"\")}).lines;");
        assertEquals("Iron Farm", Drawn.text(new String("Iron Farm")));
        Named.start(Collections.emptyList(), hashes -> {});
        GameLanguage.useAgain();
    }

    /** The game asks before it deletes a world, and a list of waystones has what people have called them. */
    @Test
    void namesOfWorldsAndPlacesStayWhereverTheyAre() {
        Drawn.said("selectWorld.deleteWarning");
        assertEquals("Iron Farm", Drawn.text(new String("Iron Farm")));
        Drawn.saidEnds();
        StandIn game = game();
        game.add("dev.example.WaystoneListScreen", "public String render(net.minecraft.client.gui.Font font) { font.width(new String(\"Iron Farm\")); return font.last; }");
        assertEquals("Iron Farm", game.run("return new dev.example.WaystoneListScreen().render(new net.minecraft.client.gui.Font());"));
    }

    /** It may be on its way into the world, or to somebody without us. */
    @Test
    void onlyWhatIsDrawnIsTranslated() throws InterruptedException {
        String[] said = new String[1];
        Thread server = new Thread(() -> said[0] = Drawn.text(new String("Iron Farm")));
        server.start();
        server.join();
        assertEquals("Iron Farm", said[0]);
        String text = "Iron Farm";
        assertSame(text, Written.sent(text));
        assertEquals(false, Marks.has(text));
    }

    /** A mod has a text out of a file of its own, and makes others of it when it draws. */
    @Test
    void whatIsMadeOfATextOfTheModpackIsKnownToo() {
        String text = new String("Iron Farm");
        assertEquals("- 철 농장 (3)", Drawn.text(Written.toString(Written.append(Written.append(new StringBuilder(), "- "), text).append(" (3)"))));
        assertEquals("철 농장", Drawn.text(Written.replaceAll(new String("Iron_Farm"), "_", " ")));
        assertEquals("Steve님, 어서 오세요", Drawn.text(Written.replace(new String("Welcome, %player%, to the pack"), "%player%", "Steve")));
        assertEquals("철", Drawn.text(Written.split(new String("Iron Farm"), " ")[0]));
        // Cut into lines that are as long as it wants them.
        String[] lines = Written.split(new String("Good luck\nout there"), "\n");
        assertEquals("행운을|빌어요", Drawn.text(lines[0]).trim() + "|" + Drawn.text(lines[1]));
        // While somebody types, it is his.
        Drawn.own();
        String typed = Written.concat(new String("Iron Farm"), "!");
        Drawn.ownEnds();
        assertEquals(false, Marks.has(typed));
    }

    @Test
    void whatIsTurnedOffStaysEnglish() {
        String text = new String("Iron Farm");
        assertEquals("철 농장", Drawn.text(text));
        GameLanguage.showFiles(false);
        GameLanguage.useAgain();
        assertEquals("Iron Farm", Drawn.text(text));
        GameLanguage.showFiles(true);
        GameLanguage.useAgain();
        assertEquals("철 농장", Drawn.text(text));
    }
}
