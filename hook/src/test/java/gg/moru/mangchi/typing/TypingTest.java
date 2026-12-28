package gg.moru.mangchi.typing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.ui.Hotkey;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.objectweb.asm.tree.ClassNode;

/** Somebody at the keyboard, in text fields that work as the game's own do. */
class TypingTest {
    private static final String CLIENT = "net.minecraft.client";
    private static final String COMPONENTS = CLIENT + ".gui.components";
    private static final String FONT = CLIENT + ".gui.font";
    private static final String SIGNS = CLIENT + ".gui.screens.inventory";
    private static final String CHAT = "net.minecraft.network.chat";
    private static final String UTIL = "net.minecraft.util";
    private static final String MOD = "some.mod";
    private static final String FTB = "dev.ftb.mods.ftblibrary.ui";
    /** The field, or the screen, tells of each change it has seen. */
    private static final String SEEN = "return Player.seen();";

    private StandIn game;
    private boolean isOn;

    @BeforeEach
    void start() {
        StandIn.likeMojang("1.20.1");
        isOn = true;
        Typing.open(StandIn.LOG, () -> isOn);
        game = new StandIn(both(), "java.util", "java.util.function", CLIENT, COMPONENTS, COMPONENTS + ".events", FONT, CHAT, UTIL, MOD, FTB);
        game.add(CHAT + ".Style", "public static final Style EMPTY = new Style(); public String mark = \"\";"
                + "public Style withUnderlined(Boolean on) { Style style = new Style(); style.mark = \"_\"; return style; }");
        game.add(UTIL + ".FormattedCharSequence", "public final String text; private FormattedCharSequence(String text) { this.text = text; }"
                + "public static FormattedCharSequence forward(String text, Style style) { return new FormattedCharSequence(style.mark + text + style.mark); }"
                + "public static FormattedCharSequence composite(FormattedCharSequence first, FormattedCharSequence second) { return new FormattedCharSequence(first.text + second.text); }");
        game.add(COMPONENTS + ".events.ContainerEventHandler", "public Object getFocused() { return null; }");
        game.add(CLIENT + ".Screen extends ContainerEventHandler", "public boolean charTyped(char letter, int modifiers) { return false; }"
                + "public boolean keyPressed(int key, int scan, int modifiers) { return false; }");
        game.add(CLIENT + ".Minecraft", "public Screen screen;");
        game.add(CLIENT + ".KeyboardHandler", "public final Minecraft game = new Minecraft(); public final List<Integer> keys = new ArrayList<>();"
                + "public void keyPress(long window, int key, int scan, int action, int modifiers) {"
                + "  if (window == 7 && action != 0) { keys.add(key); if (game.screen != null) game.screen.keyPressed(key, scan, modifiers); } }"
                + "private void charTyped(long window, int letter, int modifiers) {"
                + "  if (window == 7 && game.screen != null) { Runnable hand = () -> game.screen.charTyped((char) letter, modifiers); hand.run(); } }"
                + "public void real(int letter, int modifiers) { charTyped(7, letter, modifiers); }");
        // Large letters are typed with Shift. "<" is Backspace, "|" the key between Korean and English, "^" the arrow to the left.
        game.add(CLIENT + ".Player", "public static final KeyboardHandler HANDLER = new KeyboardHandler();"
                + "public static final List<String> SEEN = new ArrayList<>();"
                + "public static String seen() { String all = String.join(\" \", SEEN); SEEN.clear(); return all; }"
                + "public static void press(int key, int modifiers) { HANDLER.keyPress(7, key, 0, 1, modifiers); HANDLER.keyPress(7, key, 0, 0, modifiers); }"
                + "public static void type(String keys) { for (char key : keys.toCharArray()) {"
                + "  if (key == '<') press(259, 0); else if (key == '|') press(346, 0); else if (key == '^') press(263, 0); else {"
                + "    int shift = Character.isUpperCase(key) ? 1 : 0;"
                + "    HANDLER.keyPress(7, Character.toUpperCase(key), 0, 1, shift); HANDLER.real(key, shift); HANDLER.keyPress(7, Character.toUpperCase(key), 0, 0, shift); } } }"
                + "public static void in(Screen screen) { HANDLER.game.screen = screen; }");
        game.add(COMPONENTS + ".EditBox extends Screen", "private String value = \"\"; private int cursorPos; private int highlightPos;"
                + "public int most = 256; public Predicate<String> filter = text -> true; public Consumer<String> responder = Player.SEEN::add;"
                + "public String getValue() { return value; }"
                + "private final BiFunction<String, Integer, FormattedCharSequence> formatter = (text, from) -> FormattedCharSequence.forward(text, Style.EMPTY);"
                + "public String drawn() { return formatter.apply(value.substring(0, cursorPos), 0).text + formatter.apply(value.substring(cursorPos), cursorPos).text; }"
                + "public String where() { return value.substring(0, cursorPos) + '|' + value.substring(cursorPos) + (cursorPos == highlightPos ? \"\" : \" from \" + highlightPos); }"
                + "public void put(String text, int cursor, int mark) { value = text; cursorPos = cursor; highlightPos = mark; }"
                + "public boolean canConsumeInput() { return true; }"
                + "public void insertText(String text) { int from = Math.min(cursorPos, highlightPos); int to = Math.max(cursorPos, highlightPos);"
                + "  int room = most - value.length() - (from - to); if (room < text.length()) text = text.substring(0, room);"
                + "  String now = new StringBuilder(value).replace(from, to, text).toString();"
                + "  if (filter.test(now)) { value = now; cursorPos = from + text.length(); highlightPos = cursorPos; responder.accept(value); } }"
                + "public boolean charTyped(char letter, int modifiers) { insertText(Character.toString(letter)); return true; }"
                + "public boolean keyPressed(int key, int scan, int modifiers) {"
                + "  if (key == 263) { cursorPos = Math.max(0, cursorPos - 1); highlightPos = cursorPos; return true; }"
                + "  if (key == 65 && modifiers == 2) { cursorPos = value.length(); highlightPos = 0; return true; }"
                + "  if (key != 259) return false; if (cursorPos == highlightPos) highlightPos = Math.max(0, cursorPos - 1); insertText(\"\"); return true; }");
        // A line of a sign knows only how to ask for its text, and moves its cursor before it knows whether the new one fits.
        game.add(FONT + ".TextFieldHelper extends Screen", "public String line = \"\"; private int cursorPos; private int selectionPos; public int most = 100;"
                + "public String where() { return line.substring(0, cursorPos) + '|' + line.substring(cursorPos) + (cursorPos == selectionPos ? \"\" : \" from \" + selectionPos); }"
                + "private void insertText(String text, String more) { if (cursorPos != selectionPos) {"
                + "    int from = Math.min(cursorPos, selectionPos); text = text.substring(0, from) + text.substring(Math.max(cursorPos, selectionPos)); cursorPos = from; selectionPos = from; }"
                + "  String now = new StringBuilder(text).insert(cursorPos, more).toString();"
                + "  if (now.length() <= most) { line = now; Player.SEEN.add(line); cursorPos += more.length(); selectionPos = cursorPos; } }"
                + "public boolean charTyped(char letter, int modifiers) { insertText(line, Character.toString(letter)); return true; }"
                + "public boolean keyPressed(int key, int scan, int modifiers) { if (key == 259 && cursorPos > 0) {"
                + "  line = line.substring(0, cursorPos - 1) + line.substring(cursorPos); cursorPos--; selectionPos = cursorPos; Player.SEEN.add(line); } return true; }");
        game.add(SIGNS + ".AbstractSignEditScreen", "private String all = \"\"; private int paint(Object font, String text, float x, int y, boolean isClear) {"
                + "  all += text + (x == 1 && y == 2 && isClear ? \" \" : \"?\"); return 0; }"
                + "public String drawn(String... lines) { for (String line : lines) paint(this, line, 1, 2, true); return all; }");
        // A chest of a mod's. It has a search, and nobody has clicked on it.
        game.add(SIGNS + ".AbstractContainerScreen extends Screen", "");
        game.add(MOD + ".Chest extends " + SIGNS + ".AbstractContainerScreen", "public boolean charTyped(char letter, int modifiers) { Player.SEEN.add(\"\" + letter); return false; }");
        game.add(MOD + ".Recipes extends Screen", "private final EditBox search = null; public boolean charTyped(char letter, int modifiers) { Player.SEEN.add(\"\" + letter); return false; }");
        // A chest whose search takes the first letter that comes, whether somebody has clicked on it or not.
        game.add(MOD + ".Terminal extends " + SIGNS + ".AbstractContainerScreen", "public final EditBox box = new EditBox(); private boolean isFocused;"
                + "public boolean charTyped(char letter, int modifiers) { isFocused = true; return box.charTyped(letter, modifiers); }"
                + "public boolean keyPressed(int key, int scan, int modifiers) { return isFocused && box.keyPressed(key, scan, modifiers); }");
        // FTB Library's says by a field and by a method of the same name whether somebody writes in it.
        game.add(FTB + ".TextBox", "private String text = \"\"; private int cursorPos; private int highlightPos; private boolean isFocused; public final boolean isFocused() { return isFocused; }"
                + "public TextBox(boolean isFocused) { this.isFocused = isFocused; }"
                + "public void insertText(String more) { int from = Math.min(cursorPos, highlightPos); text = new StringBuilder(text).replace(from, Math.max(cursorPos, highlightPos), more).toString();"
                + "  cursorPos = highlightPos = from + more.length(); Player.SEEN.add(text); }"
                + "public boolean charTyped(char letter) { if (isFocused) insertText(Character.toString(letter)); return isFocused; }"
                + "public boolean keyPressed(String key) { return isFocused; }");
        game.add(FTB + ".ScreenWrapper extends Screen", "private final TextBox[] boxes = {new TextBox(false), new TextBox(true), new TextBox(false)};"
                + "public boolean charTyped(char letter, int modifiers) { for (TextBox box : boxes) if (box.charTyped(letter)) return true; return false; }"
                + "public boolean keyPressed(int key, int scan, int modifiers) { boolean isUsed = false; for (TextBox box : boxes) isUsed |= box.keyPressed(\"\" + key); return isUsed; }");
        // A mod's own, of which nobody knows anything. Another one doesn't even say that it has taken a letter.
        game.add(MOD + ".Strange extends Screen", "public String text = \"\"; public String now() { return text + '[' + gg.moru.mangchi.typing.Typing.held() + ']'; }"
                + "public boolean charTyped(char letter, int modifiers) { text += letter; Player.SEEN.add(text); return true; }"
                + "public boolean keyPressed(int key, int scan, int modifiers) { if (key == 259 && !text.isEmpty()) {"
                + "  text = text.substring(0, text.length() - 1); Player.SEEN.add(text.isEmpty() ? \"-\" : text); } return true; }");
        game.add(MOD + ".Silent extends Strange", "public boolean charTyped(char letter, int modifiers) { super.charTyped(letter, modifiers); return false; }");
        // The same as one of the things on a screen, which has the keyboard.
        game.add(COMPONENTS + ".AbstractWidget extends ContainerEventHandler", "private int x = 10; private int y = 20; protected int height = 12;");
        game.add(MOD + ".Widget extends AbstractWidget", "public boolean charTyped(char letter, int modifiers) { Player.SEEN.add(\"\" + letter); return true; }");
        game.add(MOD + ".Form extends Screen", "private final Widget widget = new Widget(); public Object getFocused() { return widget; }");
        // Has a field of the game's, which hears of no key but of every letter.
        game.add(MOD + ".Swallowing extends Screen", "public final EditBox box = new EditBox();"
                + "public boolean charTyped(char letter, int modifiers) { return box.charTyped(letter, modifiers); }"
                + "public boolean keyPressed(int key, int scan, int modifiers) { return key == 259 && box.keyPressed(key, scan, modifiers) || true; }");
        // Hears of everything, but the screen writes into it by itself.
        game.add(MOD + ".Odd extends Screen", "public final EditBox box = new EditBox();"
                + "public boolean charTyped(char letter, int modifiers) { String text = box.getValue() + letter; Player.SEEN.add(text); box.put(text, text.length(), text.length()); return true; }"
                + "public boolean keyPressed(int key, int scan, int modifiers) { return box.keyPressed(key, scan, modifiers); }");
        // Has a key of its own, T, that leads to its field.
        game.add(CLIENT + ".Shop extends Screen", "public final EditBox box = new EditBox(); private boolean isOpen; private boolean isNew;"
                + "public boolean charTyped(char letter, int modifiers) { return isOpen && !isNew && box.charTyped(letter, modifiers); }"
                + "public boolean keyPressed(int key, int scan, int modifiers) { isNew = !isOpen; if (isOpen) return box.keyPressed(key, scan, modifiers); isOpen = key == 84; return isOpen; }");
    }

    @AfterEach
    void nothingWentWrong() {
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    private static ClassRewriter both() {
        List<ClassRewriter> all = Arrays.asList(new LetterRewriter(), new FieldRewriter(), new UnderlineRewriter());
        return new ClassRewriter() {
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
        };
    }

    private String inBox(String code) {
        return game.run("EditBox box = new EditBox(); Player.in(box); " + code);
    }

    @Test
    void everyKeyIsSeenAtOnceAndAsOneChange() {
        assertEquals("ㅎ 하 한 한ㄱ 한그 한글", inBox("Player.type(\"|gksrmf\"); " + SEEN));
        assertEquals("ㅎ 하 한 하나", inBox("Player.type(\"gksk\"); " + SEEN));
        // In the lines of a sign it is no different, nor in the fields of FTB Library.
        assertEquals("ㅎ 하 한 하나", game.run("Player.in(new TextFieldHelper()); Player.type(\"gksk\"); " + SEEN));
        assertEquals("ㅎ 하 한 하나", game.run("Player.in(new ScreenWrapper()); Player.type(\"gksk\"); " + SEEN));
    }

    @Test
    void theLastSyllableIsThereWhateverEndsTheText() {
        assertEquals("안녕", inBox("Player.type(\"|dkssud\"); Player.press(257, 0); return box.getValue();"));
        assertEquals("안ㄴ", inBox("Player.type(\"dkss\"); return box.getValue();"));
    }

    @Test
    void aKeyThatStaysDownGoesOnWriting() {
        // Until 1.19.2 the game tells a field of that only where it was asked to, while the letters come everywhere.
        String again = "gg.moru.mangchi.typing.Letters.key(Player.HANDLER, 7, 90, 0, 2, 0); Player.HANDLER.real('z', 0); ";
        assertEquals("ㅋㅋㅋ|", inBox("Player.type(\"|z\"); " + again + again + "return box.where();"));
    }

    @Test
    void englishAndWhatIsNoLetterStayWhatTheyAre() {
        assertEquals("hi 안녕! 123 ok", inBox("Player.type(\"hi |dkssud! 123 |ok\"); return box.getValue();"));
    }

    @Test
    void whereverTheCursorGoesTheNextLetterBeginsAnew() {
        assertEquals("가ㄴ|하나", inBox("box.put(\"가나\", 1, 1); Player.type(\"|gk^s\"); return box.where();"));
        // It has not moved, but somebody has clicked.
        assertEquals("ㅎㅏ|", inBox("Player.type(\"g\"); gg.moru.mangchi.typing.Typing.clicked(); Player.type(\"k\"); return box.where();"));
    }

    @Test
    void whatIsSelectedMakesRoom() {
        assertEquals("나|", inBox("box.put(\"english\", 7, 0); Player.type(\"|sk\"); return box.where();"));
        assertEquals("한|", inBox("Player.type(\"skfk\"); Player.press(65, 2); Player.type(\"gks\"); return box.where();"));
    }

    @Test
    void backspaceTakesOneJamoAndThenWholeLetters() {
        assertEquals("ㄷ 다 달 닭 달 다 ㄷ ", inBox("Player.type(\"|ekfr<<<<\"); " + SEEN));
        assertEquals("다|", inBox("Player.type(\"ekfkek<<<\"); return box.where();"));
        assertEquals("다|", game.run("TextFieldHelper line = new TextFieldHelper(); Player.in(line); Player.type(\"ekfr<<\"); return line.where();"));
        // Not when the cursor is elsewhere by now.
        assertEquals("|닭", inBox("Player.type(\"rkekfr^<\"); return box.where();"));
    }

    @Test
    void aFullFieldStaysAsItIs() {
        assertEquals("가나|", inBox("box.most = 2; Player.type(\"|rkskek\"); return box.where();"));
        assertEquals("한|", game.run("TextFieldHelper line = new TextFieldHelper(); line.most = 1; Player.in(line); Player.type(\"gksk\"); return line.where();"));
    }

    @Test
    void aFieldForNumbersTakesNoLetters() {
        assertEquals("12|34 from 1", inBox("box.put(\"1234\", 2, 1); box.filter = text -> text.matches(\"[0-9]*\"); Player.type(\"|rk\"); return box.where();"));
    }

    @Test
    void aFieldThatChangesWhatWasWrittenHasItsOwnWay() {
        assertEquals("!|", inBox("box.responder = text -> { if (!text.equals(\"!\")) box.put(\"!\", 1, 1); }; Player.type(\"|rks\"); return box.where();"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Strange", "Silent"})
    void aFieldNobodyKnowsGetsNothingButWholeSyllables(String type) {
        String field = "Strange field = new " + type + "(); Player.in(field); ";
        String enter = "Player.press(257, 0); ";
        assertEquals("안 안녕 안녕하 안녕하세 안녕하세요", game.run(field + "Player.type(\"|dkssudgktpdy\"); " + enter + SEEN));
        assertEquals("한[ㄱ]", game.run(field + "Player.type(\"gksr\"); return field.now();"));
        assertEquals("하[나]", game.run(field + "Player.type(\"gksk\"); return field.now();"));
        assertEquals("한 [] a[] 한![]", game.run(field + "Player.type(\"gks \"); String all = field.now(); field.text = \"\"; Player.type(\"|a\"); all += ' ' + field.now();"
                + "field.text = \"\"; Player.type(\"|gks!\"); return all + ' ' + field.now();"));
        // Backspace has its way with what is not in there yet, and then with what is.
        assertEquals("가[달]", game.run(field + "Player.type(\"rkekfr<\"); return field.now();"));
        assertEquals("가[]", game.run(field + "Player.type(\"rkekfr<<<<\"); return field.now();"));
        assertEquals("[]", game.run(field + "Player.type(\"rkekfr<<<<<\"); return field.now();"));
        assertEquals("한[]", game.run(field + "Player.type(\"gks\"); gg.moru.mangchi.typing.Typing.clicked(); return field.now();"));
    }

    @Test
    void whatIsNotDoneStandsBelowTheField() {
        String now = "return gg.moru.mangchi.typing.Typing.held() + Arrays.toString(gg.moru.mangchi.typing.Typing.place());";
        assertEquals("가[10, 20, 32]", game.run("Player.in(new Form()); Player.type(\"|rk\"); " + now));
        assertEquals("null", game.run("Player.type(\" \"); " + now));
        assertEquals("가null", game.run("Player.in(new Strange()); Player.type(\"rk\"); " + now));
    }

    @Test
    void whatIsNotDoneGoesWithItsScreen() {
        assertEquals("[ㅏ]", game.run("Strange first = new Strange(); Player.in(first); Player.type(\"|g\"); Strange field = new Strange(); Player.in(field); String held = gg.moru.mangchi.typing.Typing.held();"
                + "Player.type(\"k\"); return held + first.text + field.now();"));
        assertEquals("[]", game.run("Strange first = new Strange(); Player.in(first); Player.type(\"gk\"); Strange field = new Strange(); Player.in(field); Player.type(\"<\"); return first.text + field.now();"));
    }

    @Test
    void aFieldThatHearsOfNoKeysGetsWholeSyllablesToo() {
        String screen = "Swallowing screen = new Swallowing(); Player.in(screen); ";
        assertEquals("안 안녕 안녕!", game.run(screen + "Player.type(\"|dkssud!\"); " + SEEN));
        assertEquals("가|", game.run(screen + "Player.type(\"rkekfr<\"); return screen.box.where();"));
    }

    @Test
    void aFieldThatIsWrittenInAnotherWayHasNoLooseLetters() {
        assertEquals("한글|", game.run("Odd screen = new Odd(); Player.in(screen); Player.type(\"|gksrmf\"); Player.press(257, 0); return screen.box.where();"));
        assertEquals("안 안녕", game.run("Player.seen(); Player.in(new Odd()); Player.type(\"dkssud\"); Player.press(257, 0); " + SEEN));
    }

    @Test
    void theKeyThatLeadsToAFieldIsNotWrittenInIt() {
        assertEquals("하|", game.run("Shop shop = new Shop(); Player.in(shop); Player.type(\"|tgk\"); return shop.box.where();"));
    }

    @Test
    void aSearchThatTakesTheFirstLetterLosesNone() {
        assertEquals("돌 돌ㅁ 돌메 돌멩 돌멩ㅇ 돌멩이", game.run("Player.seen(); Player.in(new Terminal()); Player.type(\"|ehfapddl\"); " + SEEN));
        assertEquals("돌메 ", game.run("Terminal terminal = new Terminal(); Player.in(terminal); Player.type(\"ehfap \"); return terminal.box.getValue();"));
    }

    @Test
    void whereNobodyWritesNoOtherKeyIsPressedAndNothingShows() {
        assertEquals("[346, 82, 75, 83, 68, 259]", game.run("Player.in(new Screen()); Player.type(\"|rksd<\"); return Player.HANDLER.keys;"));
        for (String screen : new String[] {"Screen", "Chest", "Recipes"}) {
            // Backspace leads back to what was there before, and does so at once.
            assertEquals("[82, 85, 259]", game.run("Player.in(new " + screen + "()); Player.HANDLER.keys.clear(); Player.type(\"ru\"); String held = gg.moru.mangchi.typing.Typing.held();"
                    + "Player.type(\"<\"); return held + Player.HANDLER.keys;"));
        }
        // The keys to walk with, in the world.
        assertEquals("[87, 65, 83, 68]", game.run("Player.in(null); Player.HANDLER.keys.clear(); Player.type(\"wasd\"); return Player.HANDLER.keys;"));
    }

    @Test
    void aLineIsUnderTheSyllableUntilItIsDone() {
        assertEquals("가_나_다", inBox("box.put(\"가다\", 1, 1); Player.type(\"|sk\"); return box.drawn();"));
        assertEquals("가나다", inBox("box.put(\"가다\", 1, 1); Player.type(\"sk^\"); return box.drawn();"));
        String sign = "TextFieldHelper line = new TextFieldHelper(); Player.in(line); Player.type(\"%s\");"
                + "return new " + SIGNS + ".AbstractSignEditScreen().drawn(\"다\", line.line, \"_\");";
        assertEquals("다 가\u00A7n나\u00A7r _ ", game.run(String.format(sign, "rksk")));
        assertEquals("다 가나. _ ", game.run(String.format(sign, "rksk.")));
    }

    @Test
    void switchedOffItIsAsWithoutUs() {
        isOn = false;
        assertEquals("rks", inBox("Player.type(\"|rks\"); return box.getValue();"));
        isOn = true;
        assertEquals("rks간", inBox("Player.type(\"rks|rks\"); return box.getValue();"));
    }

    @Test
    void shiftAndSpaceCanBeTheKey() {
        Typing.choose(Hotkey.SHIFT_SPACE);
        try {
            String space = "Player.HANDLER.keyPress(7, 32, 0, 1, 1); Player.HANDLER.real(' ', 1); ";
            assertEquals("a가 나b", inBox("Player.type(\"a\"); " + space + "Player.type(\"rk sk\"); " + space + "Player.type(\"b\"); return box.getValue();"));
        } finally {
            Typing.choose(0);
        }
    }
}
