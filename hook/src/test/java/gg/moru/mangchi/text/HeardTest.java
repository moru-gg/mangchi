package gg.moru.mangchi.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.moru.mangchi.core.SourceHash;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** What a server sends is only what it says. */
class HeardTest {
    private static final Heard HEARD = heard(
            "Bellows ropes not tied", "풀무의 줄이 묶이지 않았어요",
            "Night watch for %s is now set to %s", "%s 야간 경비: %s",
            "Night watch for %s", "%s 야간 경비",
            "\u00A7e%s\u00A7r: \u00A7f%s", "%s은(는) %s",
            "enabled", "켜짐",
            "Party of %1$s was joined by %2$s", "%2$s님이 %1$s님의 파티에 들어왔어요",
            "Party of %1$s was joined", "%1$s님의 파티가 생겼어요",
            "%s Travel Lamp", "%s 여행 등불",
            "Took %d ms for %.1f%% of all chunks", "모든 청크의 %2$.1f%%에 %1$dms 걸렸어요",
            "Set %s to %s", "%s: %s",
            "Teleported %s to %s", "%s님을 %s(으)로 보냈어요",
            "Reloaded all rules", "Reloaded all rules",
            "Line one of %s\nand line two", "%s의 첫 줄\n그리고 둘째 줄",
            "Broken translation of %s", "%2$s 번역이 이상해요");

    /** The rows of one mod, in English and in the language that is on. */
    private static Heard heard(String... englishAndKorean) {
        Map<String, String> rows = new HashMap<>();
        Map<String, String> english = new HashMap<>();
        for (int i = 0; i < englishAndKorean.length; i += 2) {
            rows.put("moru.mmorpg." + SourceHash.hex(englishAndKorean[i]), englishAndKorean[i + 1]);
            english.put("moru.mmorpg." + SourceHash.hex(englishAndKorean[i]), englishAndKorean[i]);
        }
        rows.put("moru.shown." + SourceHash.hex("Reloaded all quests"), "퀘스트를 다시 읽었어요");
        rows.put("moru.another." + SourceHash.hex("Reloaded all quests"), "다른 모드의 말");
        rows.put("moru.short", "없음");
        Map<String, Map<String, String>> mods = Collections.singletonMap("mmorpg", english);
        Heard.from(() -> mods);
        return Heard.in(new Language(rows, true));
    }

    @Test
    void aWholeTextIsFoundAndNothingThatIsAlmostOne() {
        assertEquals("풀무의 줄이 묶이지 않았어요", HEARD.translated("Bellows ropes not tied"));
        // The modpack's own is there for this very place.
        assertEquals("퀘스트를 다시 읽었어요", HEARD.translated("Reloaded all quests"));
        for (String other : new String[] {
            "Bellows rope not tied", "Bellows ropes not tied!", "Bellows ropes not tied ",
            "bellows ropes not tied", "Bellows  ropes not tied", "\u00A7cBellows ropes not tied",
            "[Server] Bellows ropes not tied", "Bellows ropes not tied\n", "Bellows ropes",
            "Верёвки мехов не завязаны", "风箱的绳子没有系好", "ふいごの縄が結ばれていません", "풀무 줄이 안 묶였어요",
        }) {
            assertNull(HEARD.translated(other), other);
        }
    }

    @Test
    void oneWordMayBeAnybodys() {
        assertNull(HEARD.translated("enabled"));
        assertNull(HEARD.translated(" enabled "));
        assertNull(HEARD.translated(""));
    }

    @Test
    void aTextWithValuesIsFoundByWhatIsAroundThem() {
        // The shorter text would have had all the rest for its value.
        assertEquals("Steve 야간 경비: false", HEARD.translated("Night watch for Steve is now set to false"));
        assertEquals("Steve 야간 경비", HEARD.translated("Night watch for Steve"));
        assertEquals("minecraft:iron_sword 야간 경비", HEARD.translated("Night watch for minecraft:iron_sword"));
        // What stands there is a text of the same mod.
        assertEquals("Steve 야간 경비: 켜짐", HEARD.translated("Night watch for Steve is now set to enabled"));
        assertEquals("Alex님이 Steve님의 파티에 들어왔어요", HEARD.translated("Party of Steve was joined by Alex"));
        assertEquals("Steve님의 파티가 생겼어요", HEARD.translated("Party of Steve was joined"));
        assertEquals("모든 청크의 99.5%에 1,024ms 걸렸어요", HEARD.translated("Took 1,024 ms for 99.5% of all chunks"));
        assertEquals("Song of the Rain 여행 등불", HEARD.translated("Song of the Rain Travel Lamp"));
        assertEquals("길의 첫 줄\n그리고 둘째 줄", HEARD.translated("Line one of 길\nand line two"));
        assertEquals("Steve님을 Old Mill by the River(으)로 보냈어요", HEARD.translated("Teleported Steve to Old Mill by the River"));
    }

    @Test
    void aTextWithValuesIsNotFoundInWhatIsAlmostIt() {
        for (String other : new String[] {
            "Night watch for Steve is now set at false", "Night watch for Steve is set to false",
            "night watch for Steve is now set to false", "Night watch of Steve is now set to false",
            "Took a few ms for 99.5% of all chunks", "Took 7 ms for all chunks",
            // Too little of its own to tell it from anybody's words.
            "Set Strength to 5", "Set fire to the rain", "\u00A7eOld Mill\u00A7r: \u00A7fopen",
            // Nobody has a name like that.
            "Must be a Travel Lamp", "the best Travel Lamp",
            "Night watch for all the things in your bag", "Teleported everyone who was still standing near the old spawn to the island",
            "Teleported Steve to spawn\nWelcome back",
            // Translated into itself, and into something it has no value for.
            "Reloaded all rules", "Broken translation of rules",
        }) {
            assertNull(HEARD.translated(other), other);
        }
    }

    /** What has come has its mark all the same, and is translated as soon as somebody wants it. */
    @Test
    void ofModsNothingIsTranslatedWhileThatIsTurnedOff() {
        Map<String, String> rows = new HashMap<>();
        rows.put(Source.key("mmorpg", "Bellows ropes not tied"), "풀무의 줄이 묶이지 않았어요");
        rows.put(Source.key("shown", "Reloaded all quests"), "퀘스트를 다시 읽었어요");
        Heard heard = Heard.in(new Language(rows, false));
        assertNull(heard.translated("Bellows ropes not tied"));
        assertNotNull(Origin.of(heard.read("Bellows ropes not tied")));
        assertEquals("퀘스트를 다시 읽었어요", heard.translated("Reloaded all quests"));
    }

    @Test
    void whatIsNotOursIsLeftAsItIs() {
        String other = "Welcome to the jungle";
        assertSame(other, HEARD.read(other));
        assertNull(Origin.of(HEARD.read(other)));
        String ours = "Bellows ropes not tied";
        assertEquals(ours, HEARD.read(ours));
        // The next one that says the same may be what somebody has called his dog.
        assertNotSame(HEARD.read(ours), HEARD.read(ours));
    }

    @Test
    void whatWasJustWrittenOutComesBackAsItWas() {
        String text = new String("Enabled");
        Sent.add(text, false, 1_000);
        assertSame(text, Sent.find(new String("Enabled"), 2_000));
        assertNull(Sent.find("Disabled", 2_000));
        // Later somebody has called a chest that.
        assertNull(Sent.find("Enabled", 1_000 + 60_000_000_000L));
    }

    /** All quests of a modpack go out at once, and the game may stop for a while before it reads them. */
    @Test
    void manyTextsAreOnTheirWayForAsLongAsItTakes() {
        for (int i = 0; i < 20_000; i++) {
            Sent.add("Quest number " + i, false, 3_000);
        }
        long later = 3_000 + TimeUnit.SECONDS.toNanos(20);
        assertEquals("Quest number 0", Sent.find("Quest number 0", later));
        assertEquals("Quest number 19999", Sent.find("Quest number 19999", later));
        Sent.add("Windmill Road", true, 3_000);
        assertTrue(Sent.isName("Windmill Road", later));
        assertNull(Sent.find("Quest number 0", 3_000 + TimeUnit.SECONDS.toNanos(60)));
    }

    /** Both may be on their way at once: a quest, and what somebody has called his waystone. */
    @Test
    void aNameIsNoTextThatWasWrittenOut() {
        Sent.add("Windmill Hill", true, 1_000);
        assertNull(Sent.find("Windmill Hill", 2_000));
        assertTrue(Sent.isName("Windmill Hill", 2_000));
        Sent.add("Windmill Hill", false, 1_000);
        assertEquals("Windmill Hill", Sent.find("Windmill Hill", 2_000));
        assertTrue(Sent.isName("Windmill Hill", 2_000));
        assertFalse(Sent.isName("Windmill Hill", 1_000 + 60_000_000_000L));
    }
}
