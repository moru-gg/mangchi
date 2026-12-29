package gg.moru.mangchi.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import gg.moru.mangchi.core.SourceHash;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** What a mod draws out of a file that nobody but it can read, and what only looks like that. */
class DictionaryTest {
    private static final Dictionary DICTIONARY = dictionary(
            "The Study Guide", "공부 길잡이",
            "Skip the early game grind by receiving a bag full of items", "아이템이 가득 든 가방으로 초반을 넘겨요",
            "Press F to pay respects", "F 키로 조의를 표하세요",
            "&6Welcome to &lthe Island&r, stranger", "&6낯선 이여, &l섬&r에 오신 걸 환영해요",
            "\u00a7aReady to go", "\u00a7a떠날 준비 끝",
            "Warning: the void is near", "주의: 공허가 가까워요",
            "First line\nand the second", "첫 줄\n그리고 둘째 줄",
            "Good \u2014 very good", "좋아요 \u2014 아주 좋아요",
            "Emoji \ud83d\ude00 inside", "안에 \ud83d\ude00 있어요",
            "Prestige", "프레스티지",
            "Same as before", "Same as before");

    private static Dictionary dictionary(String... englishAndKorean) {
        Map<String, String> rows = new HashMap<>();
        for (int i = 0; i < englishAndKorean.length; i += 2) {
            rows.put("moru.shown." + SourceHash.hex(englishAndKorean[i]), englishAndKorean[i + 1]);
        }
        rows.put("moru.create." + SourceHash.hex("Text in the code"), "코드의 글");
        rows.put("moru.shown.not a hash", "아무 말");
        return new Dictionary(rows, true);
    }

    private static void says(String korean, String english) {
        assertEquals(korean, DICTIONARY.shown(english));
        assertEquals(korean, DICTIONARY.shown(new String(english)), "the second time");
    }

    @Test
    void aTextIsKnownByWhatItSays() {
        says("공부 길잡이", "The Study Guide");
        says("첫 줄\n그리고 둘째 줄", "First line\nand the second");
        says("좋아요 \u2014 아주 좋아요", "Good \u2014 very good");
        says("안에 \ud83d\ude00 있어요", "Emoji \ud83d\ude00 inside");
    }

    /** What a mod puts around it stays there. */
    @Test
    void coloursAndSignsAroundItStay() {
        says("\u00a7a공부 길잡이\u00a7r", "\u00a7aThe Study Guide\u00a7r");
        says("\u00a7a\u00a7l 공부 길잡이 \u00a7r", "\u00a7a\u00a7l The Study Guide \u00a7r");
        says("  공부 길잡이\n", "  The Study Guide\n");
        says("- 아이템이 가득 든 가방으로 초반을 넘겨요", "- Skip the early game grind by receiving a bag full of items");
        says("[공부 길잡이]", "[The Study Guide]");
        says("\u00a77공부 길잡이:", "\u00a77The Study Guide:");
        says("\u2022 공부 길잡이", "\u2022 The Study Guide");
    }

    @Test
    void coloursInAFileAreTheMods() {
        says("\u00a76낯선 이여, \u00a7l섬\u00a7r에 오신 걸 환영해요", "\u00a76Welcome to \u00a7lthe Island\u00a7r, stranger");
        says("\u00a76낯선 이여, \u00a7l섬\u00a7r에 오신 걸 환영해요\u00a7r", "\u00a76Welcome to \u00a7lthe Island\u00a7r, stranger\u00a7r");
        says("\u00a7a떠날 준비 끝\u00a7r", "\u00a7aReady to go\u00a7r");
    }

    /** A mod has coloured some of the words, and the file has none of that. */
    @Test
    void theSameWordsKeepTheirColour() {
        says("\u00a7r\u00a7eF\u00a7r 키로 조의를 표하세요", "Press \u00a7eF\u00a7r to pay respects");
        says("\u00a77\u00a7r\u00a7eF\u00a7r\u00a77 키로 조의를 표하세요", "\u00a77Press \u00a7eF\u00a77 to pay respects");
        says("\u00a7c주의:\u00a7r\u00a77 공허가 가까워요", "\u00a7cWarning:\u00a77 the void is near");
    }

    @Test
    void linesThatAMadeOneOfAreKnownEach() {
        says("공부 길잡이\n\nFor beginners\nF 키로 조의를 표하세요",
                "The Study Guide\n\nFor beginners\nPress F to pay respects");
    }

    @Test
    void whatAModPutsBesideItStays() {
        says("발전 과제 - 공부 길잡이", "발전 과제 - The Study Guide");
        says("Quest | 공부 길잡이 (3/5)", "Quest | The Study Guide (3/5)");
        says("\u00a76Quest - \u00a7f공부 길잡이\u00a7r", "\u00a76Quest - \u00a7fThe Study Guide\u00a7r");
        says("좋아요 \u2014 아주 좋아요 (today)", "Good \u2014 very good (today)");
        says("[3/5] 공부 길잡이 | \u00a7a떠날 준비 끝", "[3/5] The Study Guide | \u00a7aReady to go");
        // One word is only known by the class that has it, and a hyphen is no sign between two texts.
        says("발전 과제 - Prestige", "발전 과제 - Prestige");
        says("Not-The Study Guide", "Not-The Study Guide");
    }

    @Test
    void aWholeStoryIsKnownByItsLines() {
        String more = String.join("\n", Collections.nCopies(400, "nothing of ours"));
        says(more + "\n  공부 길잡이\n" + more, more + "\n  The Study Guide\n" + more);
        assertSame(more, DICTIONARY.shown(more));
    }

    /** A mod breaks a text itself where a line gets too long. */
    @Test
    void breaksInTheMiddleOfItAreTheMods() {
        says("아이템이 가득 든 가방으로 초반을 넘겨요", "Skip the early game grind\nby receiving a bag\nfull of items");
    }

    @Test
    void whatIsAlmostTheSameIsNot() {
        for (String other : new String[] {
            "The Study Guid", "the study guide", "The  Study Guide", "The Study Guide 2", "My The Study Guide", "The Study",
            "Prestige", "\u00a76Prestige", "Prestige:", "Study", "", " ", "\u00a7", "\u00a7a", "12 / 64", "F", "The", "Text in the code",
            "Same as before", "Steve: The Study Guide", "<Steve> The Study Guide", "공부 길잡이", "The Study Guide 공부", "\ud83d and half a letter",
        }) {
            assertSame(other, DICTIONARY.shown(other), other);
            assertSame(other, DICTIONARY.shown(other), other);
        }
    }

    /** The game asks for the same texts again and again, and in between for others that have their place. */
    @Test
    void manyOthersDoNotGetInTheWay() {
        for (int i = 0; i < 20_000; i++) {
            String other = "Block at place " + i;
            assertSame(other, DICTIONARY.shown(other));
        }
        says("공부 길잡이", "The Study Guide");
        String longest = IntStream.range(0, 2_000).mapToObj(i -> "word").collect(Collectors.joining(" "));
        assertSame(longest, DICTIONARY.shown(longest));
    }

    @Test
    void aLanguageWithoutAnyLeavesAllAsItIs() {
        String text = "The Study Guide";
        assertSame(text, new Dictionary(new HashMap<>(), true).shown(text));
    }

    /** By the same hash as the app's, whatever letters are in it. */
    @Test
    void aTextOfAnyLengthIsFound() {
        StringBuilder text = new StringBuilder("A \u00e9\u2013\ud83d\ude00 b");
        while (text.length() < 700) {
            text.append(text.length() % 7 == 0 ? " \u00fc" : "x");
            assertEquals("이거예요", dictionary(text.toString(), "이거예요").shown(text.toString()));
        }
    }
}
