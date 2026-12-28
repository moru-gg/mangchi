package gg.moru.mangchi.v1_12;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.screen.Entrance;
import gg.moru.mangchi.text.GameLanguage;
import gg.moru.mangchi.typing.Rewriters;
import gg.moru.mangchi.typing.Typing;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;

/** Korean where a screen asks LWJGL for one key after the other, and no field says whether it has taken a letter. */
class OldTypingTest {
    private static final String KEYBOARD = "org.lwjgl.input";
    private static final String CLIENT = "net.minecraft.client";
    private static final String GUI = CLIENT + ".gui";
    private static final String MOD = "some.mod";

    private StandIn game;

    @BeforeEach
    void start() {
        StandIn.likeForge("1.12.2");
        OldTyping.start(StandIn.LOG);
        List<ClassRewriter> all = new ArrayList<>(Rewriters.all(new Game(Loader.FORGE, "1.12.2", Paths.get("."), StandIn.LOG), null));
        all.add(new OldScreens());
        Typing.open(StandIn.LOG, () -> true);
        game = new StandIn(new ClassRewriter() {
            @Override
            public boolean wants(String type, byte[] bytes) {
                return all.stream().anyMatch(one -> one.wants(type, bytes));
            }

            @Override
            public boolean rewrite(ClassNode node, Origins origins) {
                boolean isChanged = false;
                for (ClassRewriter one : all) {
                    isChanged |= one.rewrite(node, origins);
                }
                return isChanged;
            }
        }, "java.util", KEYBOARD, CLIENT, GUI, GUI + ".inventory", "net.minecraft.tileentity", MOD);
        // LWJGL's own, with a queue for its buffer: each key is its number, its letter, and whether it goes down.
        game.add(KEYBOARD + ".Keyboard", "private static final class KeyEvent { private int character; private int key; private boolean state; }"
                + "private static KeyEvent current_event = new KeyEvent(); public static final Deque<int[]> QUEUE = new ArrayDeque<>();"
                + "public static boolean next() { int[] one = QUEUE.poll(); if (one == null) return false;"
                + "  current_event.key = one[0]; current_event.character = one[1]; current_event.state = one[2] == 1; return true; }"
                + "public static int getEventKey() { return current_event.key; } public static char getEventCharacter() { return (char) current_event.character; }"
                + "public static boolean getEventKeyState() { return current_event.state; } public static boolean isRepeatEvent() { return false; }"
                + "public static boolean isKeyDown(int key) { return false; } public static boolean areRepeatEventsEnabled() { return true; }"
                // Large letters are typed with Shift. "<" is Backspace, "|" the key between Korean and English.
                + "private static void press(int key, int letter) { QUEUE.add(new int[] {key, letter, 1}); QUEUE.add(new int[] {key, 0, 0}); }"
                + "public static void type(String keys) { for (char key : keys.toCharArray()) {"
                + "  if (Character.isUpperCase(key)) QUEUE.add(new int[] {42, 0, 1});"
                + "  if (key == '<') press(14, 8); else if (key == '|') press(112, 0); else press(gg.moru.mangchi.ui.OldKeys.toOld(Character.toUpperCase(key)), key);"
                + "  if (Character.isUpperCase(key)) QUEUE.add(new int[] {42, 0, 0}); } }");
        game.add(CLIENT + ".Minecraft implements java.util.concurrent.Executor", "public GuiScreen field_71462_r; public void execute(Runnable later) {}"
                + "public void frame() { if (field_71462_r != null) field_71462_r.func_146269_k(); else while (Keyboard.next()) {} }"
                + "private static Minecraft game; public static void open(GuiScreen screen) { game = new Minecraft(); game.field_71462_r = screen;"
                + "  gg.moru.mangchi.text.GameLanguage.running(game); screen.func_146194_f(); }"
                + "public static String type(String keys) { Keyboard.type(keys); game.frame(); return game.field_71462_r.text() + gg.moru.mangchi.typing.Typing.held(); }");
        game.add(GUI + ".GuiScreen", "public String text() { return null; } public void func_146194_f() {} protected void func_73869_a(char letter, int key) {}"
                + "public void func_146269_k() { while (Keyboard.next()) { char letter = Keyboard.getEventCharacter();"
                + "  if (Keyboard.getEventKey() == 0 && letter >= ' ' || Keyboard.getEventKeyState()) func_73869_a(letter, Keyboard.getEventKey()); } }");
        game.add(GUI + ".GuiTextField extends GuiScreen", "private String field_146216_j = \"\"; private int field_146224_r; private int field_146223_s; private boolean field_146213_o;"
                + "public GuiTextField() { this(true); } public GuiTextField(boolean isFocused) { field_146213_o = isFocused; } public void focus() { field_146213_o = true; }"
                + "public String text() { return field_146216_j; } public void func_146194_f() {}"
                + "public void func_146191_b(String more) { int from = Math.min(field_146224_r, field_146223_s);"
                + "  field_146216_j = new StringBuilder(field_146216_j).replace(from, Math.max(field_146224_r, field_146223_s), more).toString();"
                + "  field_146224_r = field_146223_s = from + more.length(); }"
                + "protected void func_73869_a(char letter, int key) { if (!field_146213_o) return; if (key == 14) { if (field_146224_r == field_146223_s) field_146223_s = Math.max(0, field_146224_r - 1); func_146191_b(\"\"); }"
                + "  else if (letter >= ' ') func_146191_b(String.valueOf(letter)); }");
        game.add("net.minecraft.util.text.ITextComponent", "private final String text; public ITextComponent(String text) { this.text = text; } public String func_150260_c() { return text; }");
        game.add("net.minecraft.tileentity.TileEntitySign", "public final Object[] field_145915_a = {null, new net.minecraft.util.text.ITextComponent(\"\")};");
        // Has room for three letters, and says nothing to one more.
        game.add(GUI + ".inventory.GuiEditSign extends GuiScreen", "private final TileEntitySign field_146848_f = new TileEntitySign(); private int field_146851_h = 1;"
                + "public String text() { return ((net.minecraft.util.text.ITextComponent) field_146848_f.field_145915_a[1]).func_150260_c(); }"
                + "protected void func_73869_a(char letter, int key) { String line = text(); if (key == 14 && !line.isEmpty()) line = line.substring(0, line.length() - 1);"
                + "  if (letter >= ' ' && line.length() < 3) line += letter; field_146848_f.field_145915_a[1] = new net.minecraft.util.text.ITextComponent(line); }");
        game.add(GUI + ".GuiScreenBook extends GuiScreen", "private String page = \"\"; private String field_146482_z = \"\"; private boolean field_146480_s; private String func_146456_p() { return page; }"
                + "public String text() { return page; }"
                + "protected void func_73869_a(char letter, int key) { if (key == 14 && !page.isEmpty()) page = page.substring(0, page.length() - 1); else if (letter >= ' ') page += letter; }");
        // T leads to its search.
        game.add(GUI + ".inventory.GuiContainerCreative extends GuiScreen", "private final Search search = new Search(); private boolean isOpen; public String text() { return search.text(); }"
                + "public void func_146194_f() { search.func_146194_f(); }"
                + "protected void func_73869_a(char letter, int key) { if (isOpen) search.func_73869_a(letter, key); else if (key == 20) { isOpen = true; search.focus(); } }");
        game.add(GUI + ".inventory.Search extends GuiTextField", "public Search() { super(false); } protected void func_73869_a(char letter, int key) { super.func_73869_a(letter, key); }");
        // A mod's own. What it does with its keys is to be seen too: the one for E closes it. Another one has a field, and nobody writes in it.
        game.add(MOD + ".Machine extends GuiScreen", "private final GuiTextField name = new GuiTextField(false); public String text() { return name.text() + '['; } public void func_146194_f() { name.func_146194_f(); }");
        game.add(MOD + ".Strange extends GuiScreen", "private String text = \"\"; public String text() { return text + '['; }"
                + "protected void func_73869_a(char letter, int key) { if (letter >= ' ') text += letter; else if (key == 14) text += '<'; if (key == 18) text += '#'; }");
    }

    @AfterEach
    void end() {
        assertEquals(Collections.emptyList(), StandIn.warnings());
        StandIn.likeMojang("1.20.1");
    }

    private String type(String screen, String keys) throws ReflectiveOperationException {
        game.run("Minecraft.open(new " + screen + "()); return null;");
        OldTyping.drawnAll(Entrance.screen(GameLanguage.game()));
        return game.run("return Minecraft.type(\"" + keys + "\");");
    }

    @Test
    void inAField() throws ReflectiveOperationException {
        assertEquals("ok 있다", type("GuiTextField", "ok |dlTek"));
        assertEquals("달", type("GuiTextField", "ekfr<"));
        assertEquals("", type("GuiTextField", "ekfr<<<<"));
    }

    @Test
    void onASignAndInABook() throws ReflectiveOperationException {
        assertEquals("안녕", type("GuiEditSign", "|dkssud"));
        assertEquals("하", type("GuiEditSign", "gks<"));
        assertEquals("안녕하세요", type("GuiScreenBook", "dkssudgktpdy"));
    }

    @Test
    void aFullSignStaysAsItIs() throws ReflectiveOperationException {
        assertEquals("가나달", type("GuiEditSign", "|rkskekfk"));
        assertEquals("가나", type("GuiEditSign", "rkskekqk<"));
    }

    @Test
    void aFieldNobodyKnowsGetsWholeSyllablesAndEveryKey() throws ReflectiveOperationException {
        assertEquals("한[ㄱ", type("Strange", "|gksr"));
        assertEquals("한![", type("Strange", "gks!"));
        assertEquals("[하", type("Strange", "gks<"));
        assertEquals("#[ㄷ", type("Strange", "e"));
    }

    @Test
    void aKeyThatLeadsToAFieldIsNotWrittenInIt() throws ReflectiveOperationException {
        assertEquals("한글", type("GuiContainerCreative", "|tgksrmf"));
    }

    @Test
    void whereNobodyWritesNothingShows() throws ReflectiveOperationException {
        assertEquals("[", type("Machine", "|gks"));
    }

    @Test
    void aFieldOfTheScreenBeforeIsNotMeant() throws ReflectiveOperationException {
        assertEquals("", type("GuiTextField", "|"));
        game.run("Minecraft.open(new Strange()); return null;");
        assertEquals("한[ㄱ", game.run("return Minecraft.type(\"gksr\");"));
    }
}
