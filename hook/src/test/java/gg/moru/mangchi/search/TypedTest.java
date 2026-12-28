package gg.moru.mangchi.search;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class TypedTest {
    private static void finds(String name, String... typed) {
        assertAll(Arrays.stream(typed).<Executable>map(text -> () -> assertEquals(true, Typed.of(text).in(name), text + " in " + name)));
    }

    private static void misses(String name, String... typed) {
        assertAll(Arrays.stream(typed).<Executable>map(text -> () -> assertEquals(false, Typed.of(text).in(name), text + " in " + name)));
    }

    @Test
    void firstLettersAreEnough() {
        finds("다이아몬드", "ㄷ", "ㄷㅇ", "ㄷㅇㅇㅁㄷ", "ㅇㅇㅁ", "ㅁㄷ");
        finds("다이아몬드 검", "ㄷㅇㅇㅁㄷㄱ", "ㄷㅇㅇㅁㄷ ㄱ", "ㅁㄷㄱ");
        finds("꼬마 까마귀", "ㄲㅁㄲㅁㄱ", "ㄲㅁㄱ");
        misses("다이아몬드", "ㄷㅇㅁㄷ", "ㄷㅇㅇㅁㄷㄱ", "ㄱ", "ㄸㅇㅇㅁㄷ");
        misses("까마귀", "ㄱㅁㄱ");
    }

    @Test
    void someLettersMayBeWhole() {
        finds("다이아몬드", "다ㅇㅇㅁㄷ", "다이ㅇㅁㄷ", "ㄷㅇ아ㅁㄷ", "ㄷ이아몬ㄷ", "ㄷㅇㅇㅁ드", "ㅇ아몬ㄷ");
        finds("석재 벽돌 계단", "석ㅈㅂㄷ계단", "ㅅㅈ벽ㄷ", "벽돌ㄱㄷ");
        misses("다이아몬드", "다ㅇㅁㄷ", "더ㅇㅇㅁㄷ", "ㄷㅇㅇ모ㄷ");
    }

    /** What an input method has at the cursor is one syllable, whatever belongs to the next one. */
    @Test
    void whatIsStillBeingTypedCounts() {
        // 다이아몬드, one key after the other
        finds("다이아몬드", "ㄷ", "다", "당", "다이", "다잉", "다이아", "다이암", "다이아모", "다이아몬", "다이아몬ㄷ", "다이아몬드");
        // 달걀, 과일, 의자, 갑옷, 값비싼
        finds("달걀", "ㄷ", "다", "달", "닭", "달갸", "달걀");
        finds("과일", "ㄱ", "고", "과", "광", "과이", "과일");
        finds("의자", "ㅇ", "으", "의", "읮", "의자");
        finds("갑옷", "가", "갑", "갑오", "갑옷");
        finds("값비싼 돌", "갑", "값", "값비", "값빘", "값비싸", "값비싼", "값비싼돌", "값비싼 도");
        finds("나뭇잎", "나무", "나뭇", "나뭇이", "나뭇잎");
        finds("닭고기", "달", "닭", "닭고", "닭곡", "닭고기");
        // 다 with the ㅇ of the next syllable at its foot, and first letters behind it
        finds("다이아몬드", "당ㅇㅁㄷ");
        misses("다이아몬드", "다이어", "다위", "다인", "단", "다이아먼");
        misses("과일", "괴", "가");
    }

    @Test
    void aSyllableIsNotTakenApartInTheMiddle() {
        misses("도둑", "돋ㅈ", "도두기");
        misses("간아", "가나");
        misses("각이", "가기");
        misses("안개", "앙개", "아개");
        misses("바닐라", "아", "ㅏ닐라");
    }

    @Test
    void blanksDoNotCount() {
        finds("조약돌 다듬기", "조약돌다듬기", "조약돌 다듬기", "조약 돌다듬기", " 조약돌다", "돌다", "ㅈㅇㄷㄷㄷㄱ");
        finds("조약돌계단", "조약돌 계단", "돌 계");
        finds("Iron Chest", "ironchest", "iron chest", "nch", "IRON");
        finds("철\u00A0검", "철검");
        misses("조약돌 다듬기", "조약돌기");
    }

    @Test
    void otherWritingIsComparedAsItIs() {
        finds("TNT 광차", "tnt", "tnt광차", "tntㄱㅊ", "TNT ㄱ");
        finds("엔더 상자 (2칸)", "2칸", "(2", "ㅅㅈ(2ㅋ)");
        finds("ダイヤの剣", "ダイヤ", "イヤの");
        finds("钻石剑", "石剑");
        finds("ㅋㅋ 상자", "ㅋㅋㅅ", "ㅋ");
        misses("ダイヤの剣", "だいや");
        misses("diamond", "diamomd", "ㄷ");
    }

    @Test
    void lettersMadeOfTwoAreBoth() {
        finds("가스", "ㄳ", "ㄱㅅ");
        finds("리본 가방", "ㄼ", "ㄼㄱㅂ", "ㄹㅂㄱㅂ");
        finds("불사의 토템", "ㅄ", "ㅄㅇㅌㅌ");
        misses("가스", "ㄵ");
    }

    @Test
    void whoAsksKnowsWhatKindItIs() {
        assertTrue(Typed.of("검").isSyllable);
        assertTrue(Typed.of(" 검 ").isSyllable);
        assertEquals(false, Typed.of("ㄱ").isSyllable);
        assertEquals(false, Typed.of("철검").isSyllable);
        assertTrue(Typed.of("Diamond").isLatin);
        assertTrue(Typed.of("tnt 광차").isLatin);
        assertEquals(false, Typed.of("ㄷㅇㅇ 2").isLatin);
    }

    @Test
    void nothingFindsNothing() {
        assertNull(Typed.of(""));
        assertNull(Typed.of("  "));
        assertNull(Typed.of(String.join("", java.util.Collections.nCopies(65, "가"))));
        misses("", "가", "a", "ㄱ");
        misses("   ", "ㄱ");
    }

    /** Whatever is found as it stands is found here too, but for blanks at its ends. */
    @Test
    void aPartOfANameIsInIt() {
        for (String name : new String[] {"다이아몬드 검", "값비싼 닭고기 뼈", "Iron Chest", "ㅋㅋ 상자 3", "훼손된 쇠뇌"}) {
            for (int from = 0; from < name.length(); from++) {
                for (int to = from + 1; to <= name.length(); to++) {
                    Typed typed = Typed.of(name.substring(from, to));
                    assertTrue(typed == null || typed.in(name), name + ": " + name.substring(from, to));
                }
            }
        }
    }
}
