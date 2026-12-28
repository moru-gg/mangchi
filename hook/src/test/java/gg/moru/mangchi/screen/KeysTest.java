package gg.moru.mangchi.screen;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.moru.mangchi.StandIn;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Our keys among those of a game with mods. */
class KeysTest {
    private static final String GAME = "net.minecraft.client";
    private final StandIn game = new StandIn(ScreenRewriter.start(null, null), GAME, "com.mojang.blaze3d.platform");

    /** What we need of the game's own classes, with the names Forge runs them under. */
    private Object options(String... keysOfMods) throws ReflectiveOperationException {
        StandIn.likeForge();
        game.add("com.mojang.blaze3d.platform.InputConstants", "public static class Type {"
                + " public Key m_84895_(int code) { return new Key(this, code); } }"
                + "public static class Key { final Type type; public final int code; Key(Type type, int code) { this.type = type; this.code = code; }"
                + " public Type m_84868_() { return type; } public String getString() { return code < 0 ? \"\" : \"F\" + (code - 289); } }");
        game.add(GAME + ".KeyMapping", "private InputConstants.Key f_90816_; public final String name; public static int made;"
                + "public KeyMapping(String name, int code, String category) { made++; this.name = name; f_90816_ = new InputConstants.Type().m_84895_(code); }"
                + "public boolean m_90832_(int key, int scan) { return key == f_90816_.code; }"
                + "public boolean m_90850_(KeyMapping other) { return f_90816_.code == other.f_90816_.code; }"
                + "public boolean m_90862_() { return f_90816_.code < 0; }"
                + "public void m_90848_(InputConstants.Key key) { f_90816_ = key; } public static void m_90854_() {}"
                + "public InputConstants.Key m_90863_() { return f_90816_; } public String m_90860_() { return name; }");
        StringBuilder all = new StringBuilder("new KeyMapping(\"key.jump\", 32, \"key.categories.movement\")");
        for (String key : keysOfMods) {
            all.append(", new KeyMapping(\"key.").append(key).append("\", ").append(289 + Integer.parseInt(key.substring(1)))
                    .append(", \"key.categories.mod\")");
        }
        game.add(GAME + ".Options", "public final KeyMapping[] f_92059_ = {" + all + "};"
                + "public void m_92159_(KeyMapping of, InputConstants.Key key) { of.m_90848_(key); }");
        game.run("return new Options();");
        return game.loadClass(GAME + ".Options").getDeclaredConstructor().newInstance();
    }

    @AfterEach
    void asEverywhereElse() {
        StandIn.likeMojang("1.20.1");
    }

    @Test
    void theUsualKeyIsF6() throws ReflectiveOperationException {
        Keys keys = new Keys(options("F7"), null, null, false);
        assertEquals("F6", keys.open.settle());
        assertTrue(keys.isOpen(295, 0));
        assertFalse(keys.isOriginal(295, 0));
        assertEquals("F6", keys.open.name());
        assertTrue(keys.areSet());
    }

    @Test
    void aModpackThatUsesItKeepsIt() throws ReflectiveOperationException {
        Keys keys = new Keys(options("F6", "F7"), null, null, false);
        assertEquals("F8", keys.open.settle());
        assertFalse(keys.isOpen(295, 0));
        assertTrue(keys.isOpen(297, 0));
        assertEquals("F8", keys.open.name());

        assertEquals("F8", new Keys(options("F6", "F7"), "F8", null, false).open.name(), "at the next start");
    }

    @Test
    void withoutAFreeOneThereIsNone() throws ReflectiveOperationException {
        Keys keys = new Keys(options("F6", "F7", "F8", "F9", "F10"), null, null, false);
        assertEquals("", keys.open.settle());
        assertNull(keys.open.name());
        assertFalse(keys.areSet());
        assertNull(new Keys(options(), "", null, false).open.name(), "at the next start");
    }

    @Test
    void anotherKeyComesWithWhatElseIsOnIt() throws ReflectiveOperationException {
        Keys keys = new Keys(options("F7"), null, null, false);
        assertNull(keys.open.other());
        keys.open.change(296);
        assertEquals("F7", keys.open.name());
        assertEquals("key.F7", keys.open.other());
        keys.open.change(298);
        assertEquals("F9", keys.open.name());
        assertNull(keys.open.other());
    }

    private static List<String> names(Object options) throws ReflectiveOperationException {
        List<String> names = new ArrayList<>();
        for (Object key : (Object[]) options.getClass().getField("f_92059_").get(options)) {
            names.add((String) key.getClass().getField("name").get(key));
        }
        return names;
    }

    @Test
    void withoutChangingTextsThereAreOnlyTwo() throws ReflectiveOperationException {
        Object options = options("F8");
        Field made = game.loadClass(GAME + ".KeyMapping").getField("made");
        int before = made.getInt(null);
        Keys keys = new Keys(options, null, null, false);
        assertEquals(Arrays.asList("key.jump", "key.F8", "key.mangchi.open", "key.mangchi.original"), names(options));
        assertNull(keys.edit.name());
        assertFalse(keys.isEdit(297, 0));
        assertEquals(before + 2, made.getInt(null), "for the game knows each one that was ever made");
    }

    @Test
    void theOneForChangingTextsComesAndGoes() throws ReflectiveOperationException {
        Object options = options("F8");
        Keys keys = new Keys(options, null, null, false);
        assertTrue(keys.turn(true));
        assertTrue(names(options).contains("key.mangchi.edit"));
        assertEquals("F9", keys.edit.settle(), "a modpack keeps its F8");
        assertTrue(keys.isEdit(298, 0));
        assertNull(keys.edit.other());
        keys.edit.change(299);
        assertEquals("F10", keys.edit.name());

        assertFalse(keys.turn(false));
        assertFalse(names(options).contains("key.mangchi.edit"));
        assertFalse(keys.isEdit(299, 0));
        assertNull(keys.edit.name());
        assertNull(keys.open.other());

        assertTrue(keys.turn(true));
        assertFalse(keys.turn(true), "it is there already");
        assertEquals("F10", keys.edit.name(), "as the player has left it");
        assertEquals(1, Collections.frequency(names(options), "key.mangchi.edit"));
    }

    @Test
    void ofOursEachHasItsOwn() throws ReflectiveOperationException {
        Keys keys = new Keys(options("F6", "F7"), null, null, true);
        assertEquals("F9", keys.open.settle());
        assertEquals("F8", keys.edit.settle());
        keys.open.change(297);
        assertEquals("key.mangchi.edit", keys.open.other());
        assertEquals("key.mangchi.open", keys.edit.other());
    }

    @Test
    void theOneForChangingTextsMayFindNoPlace() throws ReflectiveOperationException {
        Object options = options("F8", "F9", "F10");
        assertEquals("", new Keys(options, "F6", null, true).edit.settle());
        assertNull(new Keys(options, "F6", "", true).edit.name(), "at the next start");
    }

    @Test
    void aLetterIsForWriting() {
        Object chat = new Object();
        assertTrue(Keys.isWriting(chat, 'K'));
        assertFalse(Keys.isWriting(null, 'K'), "in the world it is a key like any other");
        assertFalse(Keys.isWriting(chat, 295));
    }

    @Test
    void theLanguageKnowsWhatTheyAreCalled() {
        // As in the game's own Korean file.
        assertEquals("원문 보기", Keys.named(Collections.singletonMap("language.code", "kor_KR")).get("key.mangchi.original"));
        assertEquals("Show the original", Keys.named(Collections.emptyMap()).get("key.mangchi.original"));
    }
}
