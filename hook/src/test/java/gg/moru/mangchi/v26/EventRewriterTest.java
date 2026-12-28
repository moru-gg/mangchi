package gg.moru.mangchi.v26;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.typing.Typing;
import java.util.Collections;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Korean where the game makes an object of every key and letter. The numbers are GLFW's first, and SDL's then. */
class EventRewriterTest {
    private static final String CLIENT = "net.minecraft.client";
    private static final String INPUT = CLIENT + ".input";
    private static final String EVENTS = CLIENT + ".gui.components.events";
    private static final String MOD = "some.mod";

    @ParameterizedTest
    @CsvSource({"26.1.2, 259, 346, 1", "26.3, 42, 230, 2", "26.3, 42, 144, 1"})
    void aSyllableGrowsAndShrinksAgainUntilItIsDone(String version, int back, int hangul, int shift) {
        StandIn.likeMojang(version);
        Typing.open(StandIn.LOG, () -> true);
        StandIn game = new StandIn(new EventRewriter(), INPUT, EVENTS, CLIENT + ".gui", MOD);
        game.add(INPUT + ".CharacterEvent", "private final int code; public CharacterEvent(int code) { this.code = code; }"
                + "public int codepoint() { return code; }");
        game.add(INPUT + ".KeyEvent", "private final int key; private final int more; public KeyEvent(int key, int scan, int more) { this.key = key; this.more = more; }"
                + "public int key() { return key; } public int scancode() { return 0; } public int modifiers() { return more; }");
        game.add(EVENTS + ".ContainerEventHandler", "public Object getFocused() { return null; }");
        game.add(CLIENT + ".gui.screens.inventory.AbstractContainerScreen", "");
        // Takes every letter, and nobody knows it.
        game.add(MOD + ".Field extends ContainerEventHandler", "public String text = \"\"; public boolean charTyped(CharacterEvent letter) { text += (char) letter.codepoint(); return true; }"
                + "public boolean keyPressed(KeyEvent event) { if (event.key() == " + back + ") text = text.substring(0, text.length() - 1); return true; }");
        game.add(CLIENT + ".gui.Gui", "public Field screen;");
        game.add(CLIENT + ".Minecraft", "public Field screen = new Field(); public Gui gui = new Gui(); { gui.screen = screen; }");
        // Large letters are typed with Shift. "<" is Backspace, "|" the key between Korean and English.
        game.add(CLIENT + ".KeyboardHandler", "private final Minecraft game = new Minecraft();"
                + "private void charTyped(long window, CharacterEvent letter) { if (window == 7) game.screen.charTyped(letter); }"
                + "private void keyPress(long window, int action, KeyEvent event) { if (window == 7 && action != 0) game.screen.keyPressed(event); }"
                + "public String type(String keys) { for (char key : keys.toCharArray()) {"
                + "  int upper = Character.toUpperCase(key); int more = Character.isUpperCase(key) ? " + shift + " : 0;"
                + "  int number = key == '<' ? " + back + " : key == '|' ? " + hangul + " : " + (back == 42 ? "gg.moru.mangchi.ui.SdlKeys.ofGlfw(upper)" : "upper") + ";"
                + "  keyPress(7, 1, new KeyEvent(number, 0, more)); if (key != '<' && key != '|') charTyped(7, new CharacterEvent(key));"
                + "  keyPress(7, 0, new KeyEvent(number, 0, more)); }"
                + "  return game.screen.text + '[' + gg.moru.mangchi.typing.Typing.held() + ']'; }");
        String keyboard = "return new " + CLIENT + ".KeyboardHandler()";
        assertEquals("ok 있다![]", game.run(keyboard + ".type(\"ok |dlTek!\");"));
        assertEquals("있[다]", game.run(keyboard + ".type(\"dlTek\");"));
        assertEquals("[달]", game.run(keyboard + ".type(\"ekfr<\");"));
        assertEquals("가[]", game.run(keyboard + ".type(\"rk Rnlf<<<<<\");"));
        assertEquals(Collections.emptyList(), StandIn.warnings());
        StandIn.likeMojang("1.20.1");
    }
}
