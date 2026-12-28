package gg.moru.mangchi.typing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.text.Normalizer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SyllableTest {
    /** What stands there after these keys. A large letter is one with Shift, {@code <} is Backspace. */
    private static String typed(String keys) {
        Syllable syllable = new Syllable();
        StringBuilder text = new StringBuilder();
        for (char key : keys.toCharArray()) {
            if (key == '<') {
                boolean isWhole = syllable.now() == 0 || !syllable.back();
                text.setLength(text.length() - 1);
                text.append(isWhole ? "" : syllable.now());
                continue;
            }
            String written = syllable.type(Syllable.letter(key, Character.isUpperCase(key)));
            text.setLength(text.length() - (syllable.isInPlace() ? 1 : 0));
            text.append(written);
        }
        return text.toString();
    }

    @ParameterizedTest
    @CsvSource({
        "dkssudgktpdy, 안녕하세요", "gksrmf, 한글", "akdlszmfovmxm, 마인크래프트",
        // two consonants on one key
        "Rkwl, 까지", "dlTek, 있다", "Whr, 쪽", "EkfQkd, 딸빵",
        // vowels of two keys
        "rhk, 과", "dho, 왜", "dhl, 외", "dnj, 워", "dnp, 웨", "dnl, 위", "dml, 의", "rOP, 걔ㅖ",
        // finals of two keys
        "ahrt, 몫", "dkswek, 앉다", "aksgdl, 많이", "ekfr, 닭", "tkfa, 삶", "sjfqek, 넓다", "rhft, 곬", "gkfx, 핥", "dmfv, 읊", "dkfgek, 앓다", "rkqt, 값",
        "qnpfr, 뷁",
    })
    void aWord(String keys, String text) {
        assertEquals(text, typed(keys));
    }

    @ParameterizedTest
    @CsvSource({
        "gksk, 하나", "dkswk, 안자", "ekfrl, 달기", "rkqtl, 갑시", "dlTj, 이써", "qkRdp, 밖에", "qkRp, 바께", "qnpfrk, 뷀가", "tkfadms, 삶은", "tkfak, 살마",
    })
    void aFinalGoesOverToTheVowelBehindIt(String keys, String text) {
        assertEquals(text, typed(keys));
    }

    @ParameterizedTest
    @CsvSource({"rkEk, 가따", "rkQk, 가빠", "rkWk, 가짜", "rkrr, 각ㄱ", "rkEE, 가ㄸㄸ"})
    void whatIsNoFinalBeginsTheNextOne(String keys, String text) {
        assertEquals(text, typed(keys));
    }

    @ParameterizedTest
    @CsvSource({"zzz, ㅋㅋㅋ", "rr, ㄱㄱ", "rt, ㄱㅅ", "rtk, ㄱ사", "qt, ㅂㅅ", "bb, ㅠㅠ", "nn, ㅜㅜ", "mm, ㅡㅡ", "hk, ㅘ", "kr, ㅏㄱ", "krk, ㅏ가", "ektkkk, 다사ㅏㅏ"})
    void lettersAloneStayAlone(String keys, String text) {
        assertEquals(text, typed(keys));
    }

    @ParameterizedTest
    @CsvSource({
        "ekfr<, 달", "ekfr<<, 다", "ekfr<<<, ㄷ", "ekfr<<<<, ''", "rhk<, 고", "Rk<<, ''", "dlT<, 이", "rkqt<, 갑",
        // the final that went over does not come back
        "gksk<, 하ㄴ", "gksk<<, 하", "gksk<<<, ''", "ekfrl<l, 달기", "rkqt<ek, 갑다", "dksd<sud, 안녕", "hk<, ㅗ", "zz<, ㅋ",
    })
    void backspaceTakesOneKeyBack(String keys, String text) {
        assertEquals(text, typed(keys));
    }

    /** By Unicode's own order of the parts, and Java's own way to take a syllable apart. */
    @Test
    void everySyllableThereIs() {
        String[] initials = "r R s e E f a q Q t T d w W c z x v g".split(" ");
        String[] vowels = "k o i O j p u P h hk ho hl y n nj np nl b m ml l".split(" ");
        String[] finals = "r R rt s sw sg e f fr fa fq ft fx fv fg a q qt t T d w c z x v g".split(" ");
        for (char all = '가'; all <= '힣'; all++) {
            String parts = Normalizer.normalize(String.valueOf(all), Normalizer.Form.NFD);
            String keys = initials[parts.charAt(0) - 0x1100] + vowels[parts.charAt(1) - 0x1161]
                    + (parts.length() == 3 ? finals[parts.charAt(2) - 0x11A8] : "");
            assertEquals(String.valueOf(all), typed(keys), keys);
        }
    }

    @Test
    void otherKeysAreNoLetters() {
        for (char key : "1;'-_[]@` ㄱ가".toCharArray()) {
            assertEquals(0, Syllable.letter(key, false), String.valueOf(key));
        }
        // Caps Lock makes them large, and only Shift makes other letters of them.
        assertEquals('ㄱ', Syllable.letter('R', false));
        assertEquals('ㄲ', Syllable.letter('r', true));
        assertEquals('ㅁ', Syllable.letter('A', true));
    }
}
