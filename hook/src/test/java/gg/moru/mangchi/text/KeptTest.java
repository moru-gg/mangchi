package gg.moru.mangchi.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.SourceHash;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What people call their things may say the same as a text of the modpack. */
class KeptTest {
    private static final String STORY = "Bring the old smith seven bars of the finest silver";
    private static final String ROAD = "The road to Iron Farm is closed until the last wolf is gone";
    private static final String LITERAL = "net.minecraft.network.chat.contents.LiteralContents";
    private static final String CONTENTS = "private final String text; public LiteralContents(String text) { this.text = text; } public String text() { return text; }";
    /** What a mod, or the game itself, does with a component: {@code say} is what stands on the screen then. */
    private static final String COMPONENT = "public final " + LITERAL + " contents; public final List<Component> siblings = new ArrayList<>();"
            + "public Component(String text) { contents = new " + LITERAL + "(text); }"
            + "public static Component read(String text) { return new Component(Written.read(new String(text))); }"
            + "public Object getContents() { return contents; } public List<Component> getSiblings() { return siblings; }"
            + "public String say() { return Drawn.text(contents.text()); }";

    @BeforeEach
    void start() {
        start("1.20.1");
    }

    private static void start(String version) {
        StandIn.likeMojang(version);
        StandIn.speak("Iron Farm", "철 농장", "Age of Power", "힘의 시대", "The Lost Mines", "잃어버린 광산", "Steel Mill", "제철소", "Bronze Gate", "청동 문", "Copper Well", "구리 우물", "Old Mill", "낡은 방앗간", STORY, "늙은 대장장이에게 최고급 은괴 일곱 개를 가져다주세요",
                ROAD, "마지막 늑대가 사라질 때까지 철 농장으로 가는 길은 막혀 있어요");
        Drawn.done();
    }

    @AfterEach
    void nothingWentWrong() {
        Drawn.done();
        StandIn.likeMojang("1.20.1");
        assertEquals(Collections.emptyList(), StandIn.warnings());
        assertEquals("철 농장", Drawn.text(new String("Iron Farm")), "what comes after it");
    }

    private static StandIn game() {
        Game made = new Game(Loader.FORGE, "1.20.1", Paths.get("."), StandIn.LOG);
        TitleRewriter.start(made);
        StandIn game = new StandIn(Arrays.asList(TextInCode.start(made, Collections::emptyMap), new OwnRewriter(), KeptRewriter.start(StandIn.LOG)),
                "java.util", "java.util.function", "net.minecraft.nbt", "net.minecraft.network", "net.minecraft.network.chat", "gg.moru.mangchi.text");
        game.add("net.minecraft.network.chat.Component", COMPONENT);
        game.add(LITERAL, CONTENTS);
        game.add("net.minecraft.network.FriendlyByteBuf", "private static final Deque<String> ALL = new ArrayDeque<>();"
                + "public String readUtf() { return readUtf(100); } public String readUtf(int most) { return new String(ALL.remove()); }"
                + "public FriendlyByteBuf writeUtf(String text) { return writeUtf(text, 100); } public FriendlyByteBuf writeUtf(String text, int most) { ALL.add(text); return this; }"
                + "public Component readComponent() { return Component.read(ALL.remove()); } public static String send(String text) { ALL.add(text); return text; }");
        game.addInterface("net.minecraft.nbt.Tag", "");
        game.add("net.minecraft.nbt.StringTag implements Tag", "private final String data; public StringTag(String data) { this.data = data; } public String getAsString() { return data; }");
        game.add("net.minecraft.nbt.CompoundTag", "public static Tag readNamedTagData(Object type, String key, String input) { return new StringTag(new String(input)); }"
                + "public static String of(String key, String input) { return ((StringTag) readNamedTagData(null, key, input)).getAsString(); }"
                + "public void put(String key, Tag value) { }");
        return game;
    }

    private static void onTheServer(Runnable work) {
        Thread server = new Thread(work, "Server thread");
        server.start();
        try {
            server.join();
        } catch (InterruptedException wrong) {
            throw new AssertionError(wrong);
        }
    }

    @Test
    void whatIsTypedIsHisWhereverItIsShown() {
        StandIn game = game();
        String box = "public String value; public String getValue() { return value; } public boolean charTyped(char letter, int more) { return true; }"
                + "public void render(net.minecraft.client.gui.Font font) { font.width(value); }";
        game.add("net.minecraft.client.gui.Font", "public int width(String text) { return Drawn.text(text).length(); }");
        game.add("net.minecraft.client.gui.components.EditBox", box);
        game.add("dev.example.ui.NameField", box);
        game.add("dev.example.ui.StationTextField", box);
        // On a screen of the mod's, by itself and with something around it.
        String shown = "var box = new %s(); box.value = new String(\"Iron Farm\"); String text = box.getValue(); return Drawn.text(text) + \"|\" + Drawn.text(\"Train to \" + text + \" - \" + 3);";
        assertEquals("Iron Farm|Train to Iron Farm - 3", game.run(String.format(shown, "net.minecraft.client.gui.components.EditBox")));
        assertEquals("Iron Farm|Train to Iron Farm - 3", game.run(String.format(shown, "dev.example.ui.StationTextField")));
        assertEquals(STORY, game.run("var box = new net.minecraft.client.gui.components.EditBox(); box.value = \"" + STORY + "\"; return Drawn.text(box.getValue());"), "as many words as he likes");
    }

    /** A map keeps its places in files of its own, and shows them on all of its screens. */
    @Test
    void aPlaceOnTheMapHasANameOnEveryScreen() {
        StandIn game = game();
        String place = "public final String name; public Waypoint(String name) { this.name = name; } public String getName() { return name; }";
        game.add("xaero.hud.minimap.waypoint.Waypoint", place);
        game.add("dev.example.Quest", place.replace("Waypoint", "Quest"));
        assertEquals("Iron Farm", game.run("return Drawn.text(new xaero.hud.minimap.waypoint.Waypoint(new String(\"Iron Farm\")).getName());"));
        Drawn.done();
        assertEquals("철 농장", game.run("return Drawn.text(new dev.example.Quest(new String(\"Iron Farm\")).getName());"));
    }

    @Test
    void whatAnotherComputerSendsIsSomebodys() {
        StandIn game = game();
        String sent = "FriendlyByteBuf.send(\"%s\"); return Drawn.text(new FriendlyByteBuf().readUtf());";
        assertEquals("Iron Farm", game.run(String.format(sent, "Iron Farm")));
        assertEquals("Iron Farm - old", game.run(String.format(sent, "Iron Farm - old")));
        // Nobody calls anything so.
        assertEquals("늙은 대장장이에게 최고급 은괴 일곱 개를 가져다주세요", game.run(String.format(sent, STORY)));
    }

    /** Some mods show what is still to be done for one, by the names that a modpack has given that. */
    @Test
    void nobodyHasCalledAnythingInAnAdvancement() {
        StandIn game = game();
        game.add("net.minecraft.network.protocol.game.ClientboundUpdateAdvancementsPacket", "public final String task;"
                + "public ClientboundUpdateAdvancementsPacket(FriendlyByteBuf in) { task = in.readUtf(); }");
        String read = "FriendlyByteBuf.send(\"Iron Farm\"); return Drawn.text(%s);";
        assertEquals("철 농장", game.run(String.format(read, "new net.minecraft.network.protocol.game.ClientboundUpdateAdvancementsPacket(new FriendlyByteBuf()).task")));
        assertEquals("Iron Farm", game.run(String.format(read, "new FriendlyByteBuf().readUtf()")));
    }

    /** The game puts a component in reading order before it draws it. That makes strings of its own, which have no mark. */
    @Test
    void whatIsMadeOfANameInTheSameFrameIsThatNameToo() {
        String name = new String("Iron Farm - old");
        new Origin.Own(name);
        assertEquals("철 농장 - old", Drawn.text(new String("Iron Farm - old")), "nobody has called anything so yet");
        assertEquals("Iron Farm - old", Drawn.text(name));
        for (String made : new String[] {"Iron Farm - old", "Iron Farm", "Iron Farm - old (3)"}) {
            assertEquals(made, Drawn.text(new String(made)));
        }
        // It is about nothing else, and not about what is known to be the modpack's.
        assertEquals("힘의 시대", Drawn.text(new String("Age of Power")));
        assertEquals("철 농장", Drawn.text(Written.read(new String("Iron Farm"))));
        Drawn.done();
        assertEquals("철 농장", Drawn.text(new String("Iron Farm")), "the next frame has none of it");
        // With something around it, and with only a part of it left.
        for (String own : new String[] {
            Written.toString(Written.append(Written.append(new StringBuilder(), "Train: "), name)), Written.toUpperCase(name), Written.substring(name, 0, 9),
        }) {
            assertEquals(own, Drawn.text(own));
            assertEquals(own, Drawn.text(new String(own)));
            Drawn.done();
        }
    }

    @Test
    void aStoryIsStillTheModpacksBesideAName() {
        String name = new String("Iron Farm");
        new Origin.Own(name);
        assertEquals("Iron Farm", Drawn.text(name));
        assertEquals("마지막 늑대가 사라질 때까지 철 농장으로 가는 길은 막혀 있어요", Drawn.text(new String(ROAD)));
        assertEquals("Iron Farm", Drawn.text(new String("Iron Farm")));
    }

    /** There the server is the same game, and knows a quest out of a file from what somebody calls his waystone. */
    @Test
    void inAWorldOfOnesOwnAQuestIsStillOne() {
        StandIn game = game();
        String written = "Thread server = new Thread(() -> new FriendlyByteBuf().writeUtf(%2$s), \"%1$s\"); server.start(); try { server.join(); } catch (InterruptedException end) { } "
                + "return Drawn.text(new FriendlyByteBuf().readUtf());";
        String quest = "new String(\"%s\")";
        String waystone = "CompoundTag.of(\"Name\", \"%s\")";
        assertEquals("힘의 시대", game.run(String.format(written, "Server thread", String.format(quest, "Age of Power"))));
        assertEquals("Age of Power", game.run(String.format(written, "Server thread", String.format(waystone, "Age of Power"))));
        // Now both are on their way, and nobody can tell them apart.
        assertEquals("Age of Power", game.run(String.format(written, "Server thread", String.format(quest, "Age of Power"))));
        assertEquals("잃어버린 광산", game.run(String.format(written, "Netty Server IO #1", String.format(quest, "The Lost Mines"))));
        // What this game sends to a server is no proof of anything.
        assertEquals("Bronze Gate", game.run(String.format(written, "Render thread", String.format(quest, "Bronze Gate"))));
    }

    @Test
    void theWorldHasNamesUnderAKeyThatSaysSo() {
        StandIn game = game();
        String read = "return Drawn.text(CompoundTag.of(\"%s\", \"Iron Farm\"));";
        for (String key : new String[] {"Name", "WaystoneName", "ftbteams:display_name", "LevelName"}) {
            assertEquals("Iron Farm", game.run(String.format(read, key)), key);
        }
        Drawn.done();
        // What somebody says in a building, and what a monster is called.
        for (String key : new String[] {"Text", "CustomName", "ame"}) {
            assertEquals("철 농장", game.run(String.format(read, key)), key);
        }
        game.add("dev.ftb.mods.ftblibrary.snbt.SNBTParser", "public String readCompound(String key) { Tag tag = new StringTag(new String(\"Iron Farm\")); new CompoundTag().put(key, tag); return Drawn.text(((StringTag) tag).getAsString()); }");
        assertEquals("Iron Farm", game.run("return new dev.ftb.mods.ftblibrary.snbt.SNBTParser().readCompound(\"ftbteams:display_name\");"));
        Drawn.done();
        assertEquals("철 농장", game.run("return new dev.ftb.mods.ftblibrary.snbt.SNBTParser().readCompound(\"title\");"));
    }

    @Test
    void aComponentThatAModReadsIsAName() {
        StandIn game = game();
        game.add("net.minecraft.network.chat.Component$Serializer", "public static Component fromJson(String json) { return Component.read(json); }");
        game.add("dev.example.Train", "public static String packet() { return new FriendlyByteBuf().readComponent().say(); }"
                + "public static String world(String name) { return Component$Serializer.fromJson(name).say(); }"
                + "public static String name(String name) { return Component$Serializer.fromJson(name).contents.text(); }");
        assertEquals("Iron Farm", game.run("FriendlyByteBuf.send(\"Iron Farm\"); return dev.example.Train.packet();"));
        assertEquals("Iron Farm", game.run("return dev.example.Train.world(\"Iron Farm\");"));
        assertEquals("Iron Farm - old", game.run("return dev.example.Train.world(\"Iron Farm - old\");"));
        assertEquals("늙은 대장장이에게 최고급 은괴 일곱 개를 가져다주세요", game.run("return dev.example.Train.world(\"" + STORY + "\");"));
        // The game itself reads what is on an item.
        assertEquals("철 농장", game.run("return Component.read(\"Iron Farm\").say();"));
        // It has just sent one of these with that name, and tells of it in the chat.
        game.run("return Written.sent(dev.example.Train.name(\"Copper Well\"));");
        assertEquals("Copper Well", game.run("return Component.read(\"Copper Well\").say();"));
        // Now the modpack says the same, which is still no name for a train.
        String said = new String("Copper Well");
        onTheServer(() -> Written.sent(said));
        assertEquals("구리 우물", game.run("return Component.read(\"Copper Well\").say();"));
        assertEquals("Copper Well", game.run("return dev.example.Train.world(\"Copper Well\");"));
        // The server had this out of a file.
        String text = new String("Steel Mill");
        onTheServer(() -> Written.sent(text));
        assertEquals("제철소", game.run("FriendlyByteBuf.send(\"Steel Mill\"); return dev.example.Train.packet();"));
    }

    @Test
    void soIsOneThatAModReadsWithACodec() {
        start("1.21.1");
        StandIn game = game();
        String literal = "net.minecraft.network.chat.contents.PlainTextContents$LiteralContents";
        game.add("net.minecraft.network.chat.Component", COMPONENT.replace(LITERAL, literal));
        game.add(literal, CONTENTS.replace("LiteralContents(", "PlainTextContents$LiteralContents("));
        game.addInterface("net.minecraft.network.codec.StreamCodec", "Object decode(String in);"
                + "default StreamCodec map(java.util.function.Function to, java.util.function.Function from) { return in -> to.apply(decode(in)); }");
        game.add("net.minecraft.network.chat.ComponentSerialization", "public static final net.minecraft.network.codec.StreamCodec STREAM_CODEC = in -> in.isEmpty() ? java.util.Optional.empty() : Component.read(in);");
        game.add("dev.example.Waystone", "static final net.minecraft.network.codec.StreamCodec NAME = ComponentSerialization.STREAM_CODEC; public static Object read(String in) { return NAME.decode(in); }");
        assertEquals("Iron Farm", game.run("return ((Component) dev.example.Waystone.read(\"Iron Farm\")).say();"));
        assertEquals("Optional.empty", game.run("return dev.example.Waystone.read(\"\");"));
        start("1.20.1");
    }

    @Test
    void anAnimalHasItsNameFromWhoItBelongsTo() {
        StandIn game = game();
        game.add("net.minecraft.world.entity.Entity", "public Component name; public Component getCustomName() { return name; }");
        game.addInterface("net.minecraft.world.entity.OwnableEntity", "UUID getOwnerUUID();");
        game.add("dev.example.Dragon extends net.minecraft.world.entity.Entity implements net.minecraft.world.entity.OwnableEntity", "public UUID owner; public UUID getOwnerUUID() { return owner; }");
        String named = "var animal = new dev.example.Dragon(); animal.name = Component.read(\"%s\"); animal.owner = %s; return animal.getCustomName().say();";
        assertEquals("Iron Farm", game.run(String.format(named, "Iron Farm", "new UUID(1, 2)")));
        assertEquals("철 농장", game.run(String.format(named, "Iron Farm", "null")));
        assertEquals("Iron Farm - old", game.run(String.format(named, "Iron Farm - old", "null")), "only a part of it is the modpack's");
        assertEquals("null", game.run("return new net.minecraft.world.entity.Entity().getCustomName();"));
    }

    @Test
    void anItemHasANameOfTheModpacksWhenItHasAllOfIt() {
        Map<String, String> rows = new HashMap<>();
        rows.put("moru.word." + SourceHash.hex("Excalibur"), "엑스칼리버");
        rows.put("moru.shown." + SourceHash.hex("Excalibur"), "엑스칼리버");
        rows.put("moru.shown." + SourceHash.hex("Iron Farm"), "철 농장");
        GameLanguage.read(rows);
        GameLanguage.use((Function<String, String>) rows::get);
        StandIn game = game();
        game.add("net.minecraft.world.item.ItemStack", "public Component name; public Component getHoverName() { return name; }");
        String named = "var item = new net.minecraft.world.item.ItemStack(); item.name = Component.read(\"%s\"); return item.getHoverName().say();";
        assertEquals("철 농장", game.run(String.format(named, "Iron Farm")));
        assertEquals("Iron Farm - old", game.run(String.format(named, "Iron Farm - old")));
        assertEquals("Excalibur", game.run(String.format(named, "Excalibur")));
        // A function has said it, and nobody called anything so.
        assertEquals("엑스칼리버", game.run("return Component.read(\"Excalibur\").say();"));
    }

    /** A script makes it while the game runs, and the server sends it on. */
    @Test
    void anItemThatAScriptHasNamedIsTheModpacks() {
        StandIn game = game();
        game.add("net.minecraft.world.item.ItemStack", "public Component name; public Component getHoverName() { return name; }");
        String made = new String("Old Mill");
        onTheServer(() -> Written.sent(made));
        assertEquals("낡은 방앗간", game.run("var item = new net.minecraft.world.item.ItemStack(); item.name = Component.read(\"Old Mill\"); return item.getHoverName().say();"));
    }

    @Test
    void aSignIsTheModpacksWhenAllOfItIs() {
        Map<String, String> rows = new HashMap<>();
        for (String[] row : new String[][] {{"Iron Farm", "철 농장"}, {"Forbidden", "출입"}, {"Section", "금지"}, {"What are you doing", "여기서 뭘"}, {"here?", "하세요?"}}) {
            rows.put("moru.shown." + SourceHash.hex(row[0]), row[1]);
        }
        rows.put("moru.sign." + SourceHash.hex("Forbidden\nSection"), "");
        rows.put("moru.sign." + SourceHash.hex("What are you doing\nhere?"), "");
        GameLanguage.read(rows);
        GameLanguage.use((Function<String, String>) rows::get);
        StandIn game = game();
        game.add("net.minecraft.world.level.block.entity.SignText", "private final Component[] lines;"
                + "public SignText(Component[] lines, Component[] filtered, Object color, boolean isGlowing) { this.lines = lines; }"
                + "public static String of(String... texts) { Component[] lines = Arrays.stream(texts).map(Component::read).toArray(Component[]::new); SignText sign = new SignText(lines, lines, null, false);"
                + "Drawn.own(); String all = \"\"; for (Component line : sign.lines) { all += line.say() + \"|\"; } Drawn.ownEnds(); return all; }");
        String sign = "return net.minecraft.world.level.block.entity.SignText.of(%s);";
        assertEquals("철 농장||", game.run(String.format(sign, "\"Iron Farm\", \"\"")));
        assertEquals("출입|=====|금지|", game.run(String.format(sign, "\"Forbidden\", \"=====\", \"Section\"")));
        assertEquals("여기서 뭘|하세요?|", game.run(String.format(sign, "\"What are you doing\", \"here?\"")));
        // Somebody has written these.
        assertEquals("Iron Farm|of Steve|", game.run(String.format(sign, "\"Iron Farm\", \"of Steve\"")));
        assertEquals("Forbidden|", game.run(String.format(sign, "\"Forbidden\"")));
        assertEquals("Section|Forbidden|", game.run(String.format(sign, "\"Section\", \"Forbidden\"")));
        assertEquals("Forbidden|Storage|Section|", game.run(String.format(sign, "\"Forbidden\", \"Storage\", \"Section\"")));
        assertEquals("Iron Farm|Section|", game.run(String.format(sign, "\"Iron Farm\", \"Section\"")));
        // Something else than the sign shows what stands on it.
        String line = Written.read(new String("Iron Farm"));
        new Origin.OnSign(line, new String[] {line, "of Steve"});
        assertEquals("Iron Farm|Iron Farm", Drawn.text(line) + "|" + Drawn.text(new String("Iron Farm")));
        Drawn.done();
        // The world is saved with it, and what says the same somewhere else has nothing to do with that.
        game.run("Component line = Component.read(\"Iron Farm\"); new net.minecraft.world.level.block.entity.SignText(new Component[] {line, Component.read(\"of Steve\")}, null, null, false); return Written.sent(line.contents.text());");
        assertEquals("철 농장", game.run("return Component.read(\"Iron Farm\").say();"));
    }
}
