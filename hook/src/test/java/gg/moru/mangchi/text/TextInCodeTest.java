package gg.moru.mangchi.text;

import gg.moru.mangchi.StandIn;
import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.core.SourceHash;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Rewriting;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A mod draws on a game whose classes have the names and shapes of the real ones, and nothing more. */
class TextInCodeTest {
    private static final Log LOG = new Log() {
        @Override
        public void info(String message) {}

        @Override
        public void warn(String message, Throwable cause) {
            throw new AssertionError(message, cause);
        }
    };

    private static final String GAME_READS = "new net.minecraft.client.resources.language.LanguageManager()"
            + ".onResourceManagerReload(new net.minecraft.server.packs.resources.ResourceManager() {});";

    private Loaded loaded;

    @BeforeEach
    void start() throws Exception {
        StandIn.likeMojang("1.20.1");
        loaded = new Loaded(17);
    }

    @Test
    void translatesWhatIsDrawn() throws Exception {
        rows("Only dry clay can be fired", "마른 점토만 구울 수 있어요", "Quit", "끝내기");
        assertEquals("마른 점토만 구울 수 있어요", drawn("font.draw(\"Only dry clay can be fired\")"));
        assertEquals("끝내기", drawn("font.draw(new Literal(\"Quit\"))"));
        assertEquals("끝내기", drawn("font.draw(Text.of(\"Quit\"))"));
        assertEquals("Not in the file", drawn("font.draw(\"Not in the file\")"));
    }

    @Test
    void translatesTheFrameOfAJoinedText() throws Exception {
        rows("Fired %s bricks", "벽돌 %s개를 구웠어요", "%s of %s", "%2$s 가운데 %1$s", "Speed: %s%%", "속도: %s%%");
        assertEquals("벽돌 3개를 구웠어요", drawn("int n = 3; font.draw(\"Fired \" + n + \" bricks\")"));
        assertEquals("10 가운데 2", drawn("int n = 2; font.draw(new Literal(n + \" of \" + n * 5))"));
        assertEquals("속도: 12%", drawn("int n = 12; font.draw(\"Speed: \" + n + \"%\")"));
    }

    @Test
    void leavesClassesThatReachIntoJavaItself() throws Exception {
        rows("Only dry clay can be fired", "마른 점토만 구울 수 있어요");
        assertEquals("Only dry clay can be fired",
                drawn("Object unsafe = sun.misc.Unsafe.class; font.draw(\"Only dry clay can be fired\")"));
    }

    /** The value is the name of something in the code, for which there is no text. */
    @Test
    void translatesAJoinedTextWithTheValueInIt() throws Exception {
        rows("%s Bounty ", "%s 의뢰 ", "Rare Bounty ", "희귀 의뢰 ");
        String title = "String rarity = String.valueOf(new char[] {%s}); font.draw(rarity + \" Bounty \")";
        assertEquals("희귀 의뢰 ", drawn(title.replace("%s", "'R', 'a', 'r', 'e'")));
        assertEquals("Odd 의뢰 ", drawn(title.replace("%s", "'O', 'd', 'd'")));
    }

    @Test
    void translatesValuesThatAreTexts() throws Exception {
        rows("Mode: %s", "모드: %s", "Enabled", "켜짐", "Range: ", "범위: ", "%s blocks", "%s칸");
        assertEquals("모드: 켜짐", drawn("boolean on = true; font.draw(\"Mode: \" + (on ? \"Enabled\" : \"Disabled\"))"));
        assertEquals("[켜짐]", drawn("String mode = \"Enabled\"; font.draw(\"[\" + mode + \"]\")"));
        assertEquals("§a켜짐", drawn("font.draw(String.format(\"§a%s\", \"Enabled\"))"));
        assertEquals("범위: 5칸",
                drawn("int n = 5; String all = \"Range: \"; all += n; all += \" blocks\"; font.draw(all)"));
    }

    /** What the code chooses stands in front of the value in English, and behind it in Korean. */
    @Test
    void translatesTheSentenceAroundAChoice() throws Exception {
        rows("Greater than %s", "%s 초과", "From ", "최소 ", "100%% of %s", "%s의 100%%");
        String range = "boolean open = %s; float least = 450; font.draw((open ? \"Greater than \" : \"From \") + least)";
        assertEquals("450.0 초과", drawn(range.replace("%s", "true")));
        assertEquals("최소 450.0", drawn(range.replace("%s", "false")));
        assertEquals("돌의 100%", drawn("String part = \"100% of \", of = new String(new char[] {'돌'}); font.draw(part + of)"));
        // Somebody typed the same words.
        assertEquals("Greater than 450.0", drawn(
                "String typed = new String(\"Greater than \".toCharArray()); float least = 450; font.draw(typed + least)"));
    }

    @Test
    void translatesFormats() throws Exception {
        rows("Set %s to %.1f", "%s의 값을 %.1f로 했어요", "Took %d ms", "%dms 걸렸어요");
        assertEquals("speed의 값을 0.5로 했어요",
                drawn("font.draw(String.format(java.util.Locale.ROOT, \"Set %s to %.1f\", \"speed\", 0.5))"));
        assertEquals("7ms 걸렸어요", drawn("font.draw(\"Took %d ms\".formatted(7))"));
    }

    /** Mods for Java 8 join with a StringBuilder, so there each piece is a text. */
    @Test
    void translatesThePiecesOfABuilder() throws Exception {
        String joined = "int n = 3; font.draw(\"Fired \" + n + \" bricks\")";
        String built = "StringBuilder all = new StringBuilder(\"Trains: \"); all.append(2).append(\", and \");"
                + "all.append(\"nobody waits\").insert(0, \"§a\"); font.draw(all.toString())";
        for (int release : new int[] {8, 17}) {
            loaded = new Loaded(release);
            rows("Fired ", "구운 벽돌 ", " bricks", "개", "Trains: ", "열차: ", "nobody waits", "기다리는 사람 없음");
            assertEquals(release == 8 ? "구운 벽돌 3개" : "Fired 3 bricks", drawn(joined));
            assertEquals("§a열차: 2, and 기다리는 사람 없음", drawn(built));
        }
    }

    /** Some mods for 1.12.2 are made for a Java that links nothing. */
    @Test
    void translatesTheTextsOfOldClasses() throws Exception {
        loaded = new Loaded(8, 50);
        rows("Fired ", "구운 벽돌 ", " bricks", "개", "Trains: ", "열차: ", "Quit", "끝내기");
        assertEquals("구운 벽돌 3개", drawn("int n = 3; font.draw(\"Fired \" + n + \" bricks\")"));
        assertEquals("열차: 2", drawn("StringBuilder all = new StringBuilder(\"Trains: \"); font.draw(all.append(2).toString())"));
        assertEquals("true", drawn("font.draw(String.valueOf(\"Quit\" == \"Quit\"))"));
    }

    /** Until 1.18 a component has no contents, but is them. */
    @Test
    void translatesAComponentThatIsItsText() throws Exception {
        rows("Quit", "끝내기");
        assertEquals("끝내기", drawn("net.minecraft.network.chat.Component text = () -> \"Quit\"; font.draw(text)"));
        assertEquals("Quit", drawn("net.minecraft.network.chat.Component text = () -> \"Quit\"; font.last = text.getContents()"));
    }

    @Test
    void translatesWhatIsMadeForTheFont() throws Exception {
        rows("Learn more", "더 알아보기");
        String style = "new net.minecraft.network.chat.Style()";
        assertEquals("더 알아보기", drawn("font.last = new net.minecraft.client.StringSplitter().splitLines(\"Learn more\", 5, " + style + ").get(0)"));
        assertEquals("더 알아보기", drawn("font.last = net.minecraft.util.FormattedCharSequence.forward(\"Learn more\", " + style + ").said()"));
    }

    @Test
    void doesTheSameToTheTranslation() throws Exception {
        rows("Quit the %game%", "%game% 끝내기", "Quit", "Beenden", " Save ", " 저장 ", "Back", "뒤로");
        assertEquals("Create 끝내기", drawn("font.draw(\"Quit the %game%\".replace(\"%game%\", \"Create\"))"));
        // The translation has what means something in a pattern; then the text stays as it was.
        loaded.run(language("moru.create", "Five", "$5"));
        assertEquals("Five!", drawn("font.draw(\"No!\".replaceAll(\"No\", \"Five\"))"));
        rows("Quit the %game%", "%game% 끝내기", "Quit", "Beenden", " Save ", " 저장 ", "Back", "뒤로");
        assertEquals("BEENDEN", drawn("font.draw(\"Quit\".toUpperCase(java.util.Locale.ROOT))"));
        assertEquals("beenden!", drawn("font.draw(\"Quit\".concat(\"!\").toLowerCase())"));
        assertEquals("저장", drawn("font.draw(\" Save \".trim())"));
        assertEquals("Steve", drawn("String player = new String(\"Steve\");"
                + " font.draw(player.replace(\"%player%\", \"Quit\"))"));
        assertEquals("*Beenden", drawn("String name = \"Quit\";"
                + " font.draw(mcjty.theoneprobe.apiimpl.client.ElementTextRender.stylify(\"{=n=}\" + name))"));
        assertEquals("저장 | 뒤로", drawn("font.draw(String.join(\"| \", \" Save \".trim() + \" \", \"Back\"))"));
        assertEquals("Beenden, 뒤로",
                drawn("font.draw(String.join(\", \", java.util.Arrays.asList(\"Quit\", \"Back\")))"));
    }

    @Test
    void translatesWhatIsCutOut() throws Exception {
        rows("w Speed:Only one train\nmay wait here", "w 속도:열차 하나만\n여기서 기다려요", "Hello", "안녕하세요");
        String text = "String text = \"w Speed:Only one train\\nmay wait here\"; font.draw(";
        assertEquals("속도:열차 하나만\n여기서 기다려요", drawn(text + "text.split(\" \", 2)[1])"));
        assertEquals("여기서 기다려요", drawn(text + "text.split(\"\\n\")[1])"));
        assertEquals("열차 하나만", drawn(text + "text.substring(text.indexOf(':') + 1).split(\"\\n\")[0])"));
        assertEquals("안녕하세요", drawn("String text = \"Hello\"; "
                + "font.draw(text.substring(0, 1).toUpperCase() + text.substring(1))"));
    }

    /** What a mod asks a component to say and draws itself. */
    @Test
    void translatesWhatAComponentSays() throws Exception {
        rows("Quit", "끝내기");
        assertEquals("§l끝내기", drawn("font.draw(\"§l\" + new Literal(\"Quit\").getString())"));
        assertEquals("true", drawn("font.draw(String.valueOf(new Literal(\"Quit\").getString().equals(\"Quit\")))"));
    }

    /** A mod goes on behind what fitted, in its own text. */
    @Test
    void cutsWhatDoesNotFit() throws Exception {
        rows("One two three four five", "하나 둘 셋 넷 다섯", "Yes", "그럼요, 물론이에요");
        assertEquals("하나 둘 ", drawn("font.draw(font.cut(\"One two three four five\", 5))"));
        String wrap = "String left = %s; String all = \"\"; while (!left.isEmpty()) {"
                + " String line = font.cut(left, 5); left = left.substring(line.length()); all += line + \"|\"; }"
                + " font.draw(all)";
        assertEquals("하나 둘 |셋 넷 다|섯|", drawn(String.format(wrap, "\"One two three four five\"")));
        assertEquals("Yes", drawn("font.draw(new String(font.cut(\"Yes\", 100)))"));
        assertEquals("그럼요, 물론이에요|", drawn(String.format(wrap, "\"Yes\"").replace("5)", "20)")));
        assertEquals("One t|wo th|ree f|our f|ive|",
                drawn(String.format(wrap, "new String(\"One two three four five\")")));
    }

    /** Whatever a mod's object does when it is asked what it says, it does as often as without us. */
    @Test
    void asksAnObjectOnce() throws Exception {
        rows("Said: %s", "말: %s", "Says %s", "%s라고 해요", "Is it: %b", "그런가: %b", "Hash %h", "해시 %h");
        String once = "int[] asked = {0}; Object object = new Object() { public String toString() {"
                + " if (asked[0]++ > 0) throw new IllegalStateException(); return \"it\"; }"
                + " public int hashCode() { return 0xBEE + asked[0]; } }; font.draw(";
        assertEquals("말: it", drawn(once + "\"Said: \" + object)"));
        assertEquals("it라고 해요", drawn(once + "String.format(\"Says %s\", object))"));
        assertEquals("해시 bee", drawn(once + "String.format(\"Hash %h\", object))"));
        assertEquals("그런가: false", drawn("font.draw(String.format(\"Is it: %b\", (Object) null))"));
        assertEquals("말: null", drawn("Object nothing = null; font.draw(\"Said: \" + nothing)"));
        assertEquals("On 2026-01-02",
                drawn("font.draw(String.format(\"On %tF\", java.time.LocalDate.of(2026, 1, 2)))"));
        assertEquals("Quit, now", drawn("Iterable<String> once = java.util.stream.Stream.of(\"Quit\", \"now\")::iterator;"
                + " font.draw(String.join(\", \", once))"));
    }

    /** Most of what mods join has no row, and is not remembered. */
    @Test
    void remembersWhatHasARow() throws Exception {
        rows("startup", "시작", "Speed: %s", "속도: %s");
        assertEquals("속도: 3", drawn("int n = 3; font.draw(\"Speed: \" + n)"));
        assertEquals("시작", drawn("font.draw(\"Loading\"); font.draw(\"startup\")"));
        assertEquals("false", drawn("int n = 3; font.draw(String.valueOf("
                + "gg.moru.mangchi.text.Marks.has(\"Loaded \" + n + \" files\")))"));
        assertEquals("true", drawn("int n = 3; font.draw(String.valueOf("
                + "gg.moru.mangchi.text.Marks.has(\"Speed: \" + n)))"));
    }

    /** The chat, a search box, a sign and a server have strings of their own, whatever they say. */
    @Test
    void leavesWhatNoClassHasWritten() throws Exception {
        rows("Quit", "끝내기", "Only dry clay can be fired", "마른 점토만 구울 수 있어요", "Speed: %s", "속도: %s");
        assertEquals("Quit", drawn("font.draw(new String(\"Quit\"))"));
        assertEquals("Only dry clay can be fired",
                drawn("font.draw(new Literal(new String(\"Only dry clay can be fired\")))"));
        assertEquals("속도: 3", drawn("int n = 3; font.draw(\"Speed: \" + n)"));
        assertEquals("Speed: 3", drawn("int n = 3; font.draw(new String(\"Speed: \" + n))"));
        assertEquals("Quit", drawn("net.minecraft.client.gui.components.EditBox box = "
                + "new net.minecraft.client.gui.components.EditBox(); box.setValue(\"Quit\"); font.draw(box.value)"));
    }

    @Test
    void givesEachModItsOwnTranslation() throws Exception {
        rows("Back", "뒤로");
        assertEquals("뒤로", drawn("font.draw(\"Back\")"));
        String other = "font.draw(\"Back\"); font.draw(\"To the \" + font.last.toLowerCase());";
        assertEquals("To the back", loaded.run("other", other));
        assertEquals("Back", loaded.run("other", "font.draw(\"Back\");"));
        loaded.run(language("moru.create", "Back", "뒤로", "moru.other", "Back", "등"));
        assertEquals("뒤로", drawn("font.draw(\"Back\")"));
        assertEquals("등", loaded.run("other", "font.draw(\"Back\");"));
    }

    /** What a mod draws of another's is still the other's. */
    @Test
    void followsATextIntoAnotherMod() throws Exception {
        rows("Back", "뒤로");
        loaded.run("System.getProperties().put(\"test.text\", \"Back\");");
        assertEquals("뒤로", loaded.run("other", "font.draw((String) System.getProperties().get(\"test.text\"));"));
    }

    @Test
    void measuresWhatItDraws() throws Exception {
        rows("Quit", "게임 끝내기");
        assertEquals("6", drawn("font.draw(String.valueOf(font.width(\"Quit\")))"));
    }

    @Test
    void leavesWhatTheProgramReads() throws Exception {
        rows("Quit", "끝내기");
        assertEquals("Quit true", drawn("String text = \"Quit\"; font.draw(text); "
                + "font.draw(new String(new Literal(text).getString()) + \" \" + text.equals(\"Quit\"))"));
    }

    @Test
    void leavesTheEnglishWhenARowDoesNotFit() throws Exception {
        rows("Fired %s bricks", "벽돌 %s개를 %s에서 구웠어요", "Took %d ms", "%s %s ms");
        assertEquals("Fired 3 bricks", drawn("int n = 3; font.draw(\"Fired \" + n + \" bricks\")"));
        assertEquals("Took 7 ms", drawn("font.draw(String.format(\"Took %d ms\", 7))"));
    }

    /** JEI reads the English file to search in it; that does not turn the language off. */
    @Test
    void keepsTheLanguageThatIsOn() throws Exception {
        rows("Quit", "끝내기");
        loaded.run("new net.minecraft.client.resources.language.ClientLanguage(new java.util.HashMap<>(), false);");
        assertEquals("끝내기", drawn("font.draw(\"Quit\")"));
    }

    /** Some mods put a language of their own around the game's. */
    @Test
    void asksTheLanguageAModPutAroundIt() throws Exception {
        String inject = "net.minecraft.locale.Language.inject(";
        loaded.run(language("moru.create", "Quit", "끝내기").replace(inject, "net.minecraft.locale.Language inner = (")
                + inject + "new net.minecraft.locale.Language() {"
                + " public String getOrDefault(String key, String otherwise) { return inner.getOrDefault(key, otherwise); }"
                + " });");
        assertEquals("끝내기", drawn("font.draw(\"Quit\")"));
    }

    /** Mods have code in the game's languages, with texts of its own in it, which asks for a language again. */
    @Test
    void asksALanguageOnlyWhenItComesOn() throws Exception {
        String inject = "net.minecraft.locale.Language.inject(";
        loaded.run(language("moru.create", "Quit", "끝내기").replace(inject, "net.minecraft.locale.Language inner = (")
                + inject + "new net.minecraft.locale.Language() { int asked;"
                + " public String getOrDefault(String key, String otherwise) {"
                + "  String said = \"Asked \" + ++asked + \" times for \" + key.replace(\"moru\", \"Quit\");"
                + "  if (System.getProperty(\"test.asked\") != null) throw new IllegalStateException(said);"
                + "  return inner.getOrDefault(key, otherwise); } });");
        System.setProperty("test.asked", "no more");
        try {
            assertEquals("끝내기", drawn("font.draw(\"Quit\")"));
            assertEquals("Asked 3 times", drawn("int n = 3; font.draw(\"Asked \" + n + \" times\")"));
        } finally {
            System.clearProperty("test.asked");
        }
    }

    /** Who knows more rows than the files have gives them when a language is read. */
    @Test
    void takesRowsFromOthers() throws Exception {
        Map<Object, Object> more = new HashMap<>();
        more.put("moru.create." + SourceHash.hex("From a script"), "스크립트에서");
        GameLanguage.whenRead(rows -> {
            if (more.isEmpty()) {
                return rows;
            }
            Map<Object, Object> all = new HashMap<>(more);
            all.putAll(rows);
            return all;
        });
        loaded.run(language("moru.create", "Quit", "끝내기"));
        // The next test is in the same game, so to speak.
        more.clear();
        assertEquals("끝내기", drawn("font.draw(\"Quit\")"));
        assertEquals("스크립트에서", drawn("font.draw(\"From a script\")"));
    }

    @Test
    void showsAChangedFileAtOnce() throws Exception {
        rows("Quit", "끝내기");
        loaded.run("new net.minecraft.client.Minecraft();");
        loaded.run(GAME_READS);
        assertEquals("읽음 1", drawn("font.draw(\"Quit\")"));
        readAgain();
        assertEquals("읽음 2", drawn("font.draw(\"Quit\")"));

        // A mod that has English names of its own.
        loaded.run("net.minecraft.client.resources.language.ClientLanguage.loadFrom("
                + "new net.minecraft.server.packs.resources.ResourceManager() {}, java.util.Arrays.asList(\"en_us\"), false);");
        readAgain();
        assertEquals("읽음 3", drawn("font.draw(\"Quit\")"));
        assertEquals("From another mod",
                loaded.run("font.draw(net.minecraft.locale.Language.getInstance().getOrDefault(\"another.mod\"));"));
    }

    /** One that is put there when the game has read all of its files, and not when it reads its language alone. */
    @Test
    void keepsTheLanguageOfAModAroundAChangedOne() throws Exception {
        loaded.run("new net.minecraft.client.Minecraft();");
        loaded.run(GAME_READS);
        loaded.run("net.minecraft.client.resources.language.Levels.show();");
        readAgain();
        assertEquals("읽음 2", drawn("font.draw(\"Quit\")"));
        assertEquals("15",
                loaded.run("font.draw(net.minecraft.locale.Language.getInstance().getOrDefault(\"level.15\"));"));
    }

    /** Universal Enchants puts a language of its own around whichever comes on, the original too. */
    @Test
    void showsTheOriginalAndComesBack() throws Exception {
        loaded.run("new net.minecraft.client.Minecraft();");
        loaded.run(GAME_READS);
        assertEquals("읽음 1", drawn("font.draw(\"Quit\")"));

        Original.show(Original.prepare(), LOG);
        assertEquals("Quit", drawn("font.draw(\"Quit\")"));
        loaded.run("net.minecraft.locale.Language inner = net.minecraft.locale.Language.getInstance();"
                + "net.minecraft.locale.Language.inject(new net.minecraft.locale.Language() {"
                + " public String getOrDefault(String key, String otherwise) { return inner.getOrDefault(key, otherwise); } });");
        assertEquals("Quit", drawn("font.draw(\"Quit\")"));
        Original.hide(LOG);
        assertEquals("읽음 1", drawn("font.draw(\"Quit\")"));

        // Another translation has come while the key was down.
        Original.show(Original.prepare(), LOG);
        readAgain();
        assertEquals("읽음 2", drawn("font.draw(\"Quit\")"));
        Original.hide(LOG);
        assertEquals("읽음 2", drawn("font.draw(\"Quit\")"));
    }

    private static void readAgain() throws InterruptedException {
        GameLanguage.readAgain();
        CountDownLatch isRead = new CountDownLatch(1);
        GameLanguage.beside(isRead::countDown);
        isRead.await();
    }

    @Test
    void knowsASmallWordFromTheLastStartBeforeThereIsALanguage() throws Exception {
        Drawn.use(Language.NONE);
        Marks.know(Collections.singletonMap("create", Collections.singletonMap(Source.key("create", "stop"), "stop")));
        String korean = language("moru.create", "stop", "멈춤", "moru.create", "gone", "없음");
        assertEquals("멈춤 gone", drawn(korean + " font.draw(\"stop\"); String stop = font.last; font.draw(\"gone\"); font.last = stop + \" \" + font.last"));
        Marks.know(Collections.emptyMap());
    }

    /** The modpack's go on, and what a mod has kept is translated as soon as somebody wants it. */
    @Test
    void textsInCodeStayEnglishWhileTheyAreTurnedOff() throws Exception {
        loaded.run("new net.minecraft.client.Minecraft();");
        GameLanguage.showCode(false);
        try {
            loaded.run(language("moru.create", "Quit", "끝내기", "moru.create", "on", "켜짐", "moru.shown", "Welcome!", "어서 오세요!",
                    "moru.create", "Over %s", "%s 초과", "moru.create", "%s Bounty", "%s 의뢰", "moru.create", "Rare Bounty", "희귀 의뢰"));
            assertEquals("Quit", drawn("System.getProperties().put(\"test.kept\", \"on\"); font.draw(\"Quit\")"));
            assertEquals("Over 5", drawn("boolean open = true; int least = 5; String all = (open ? \"Over \" : \"From \") + least;"
                    + " System.getProperties().put(\"test.sentence\", all); font.draw(all)"));
            assertEquals("Rare Bounty", drawn("String rarity = String.valueOf(new char[] {'R', 'a', 'r', 'e'});"
                    + " font.draw(rarity + \" Bounty\")"));
            assertEquals("어서 오세요!", Drawn.shown("Welcome!"));
        } finally {
            GameLanguage.showCode(true);
        }
        GameLanguage.useAgain();
        assertEquals("켜짐", drawn("font.draw((String) System.getProperties().remove(\"test.kept\"))"));
        assertEquals("5 초과", drawn("font.draw((String) System.getProperties().remove(\"test.sentence\"))"));
    }

    /** A quest or a script of the modpack has no mod. */
    @Test
    void translatesWhatTheModpackSays() throws Exception {
        loaded.run("new net.minecraft.client.Minecraft();");
        List<String> used = new ArrayList<>();
        GameLanguage.whenUsed(() -> used.add(Drawn.shown("Welcome!")));
        loaded.run(language("moru.shown", "Welcome!", "어서 오세요!"));
        assertEquals("어서 오세요!", Drawn.shown("Welcome!"));
        assertEquals("Welcome", Drawn.shown("Welcome"));
        assertEquals("Welcome!", Written.shown("Welcome!"));
        assertEquals("어서 오세요!", Drawn.text(Written.shown("Welcome!")));
        assertEquals("Welcome!", Drawn.text("Welcome!"));
        assertEquals(Collections.singletonList("어서 오세요!"), used);
    }

    private void rows(String... englishAndKorean) throws Exception {
        String[] rows = new String[englishAndKorean.length / 2 * 3];
        for (int i = 0; i < englishAndKorean.length / 2; i++) {
            rows[3 * i] = "moru.create";
            rows[3 * i + 1] = englishAndKorean[2 * i];
            rows[3 * i + 2] = englishAndKorean[2 * i + 1];
        }
        loaded.run(language(rows));
    }

    /** @return code that puts a language on with these rows: beginning of the key, English, Korean */
    private static String language(String... rows) {
        StringBuilder code = new StringBuilder("java.util.Map<String, String> rows = new java.util.HashMap<>();");
        for (int i = 0; i < rows.length; i += 3) {
            String key = rows[i] + "." + SourceHash.hex(rows[i + 1]);
            String text = rows[i + 2].replace("\n", "\\n");
            code.append("rows.put(\"").append(key).append("\", \"").append(text).append("\");");
        }
        return code + "net.minecraft.locale.Language.inject("
                + "new net.minecraft.client.resources.language.ClientLanguage(rows, false));";
    }

    private String drawn(String code) throws Exception {
        return loaded.run(code + ";");
    }

    /** The game and the mod in a class loader that asks the rewriter as the loaders do. */
    private static final class Loaded extends ClassLoader {
        private static final Map<String, String> GAME = new HashMap<>();

        static {
            GAME.put("net.minecraft.client.gui.Font", "package net.minecraft.client.gui;"
                    + "import net.minecraft.network.chat.*; import java.util.Optional;"
                    + "public class Font { public String last;"
                    + " public int draw(String text) { return line(text); }"
                    + " public int draw(FormattedText text) {"
                    + "  text.visit((style, part) -> { line(part); return Optional.empty(); }, new Style()); return 0; }"
                    + " public int width(String text) { return text.length(); }"
                    + " private final Splitter splitter = new Splitter();"
                    + " public String cut(String text, int width) { return splitter.head(text, width, new Style()); }"
                    + " private int line(String text) { last = text; return text.length(); } }");
            GAME.put("net.minecraft.client.gui.Splitter", "package net.minecraft.client.gui; public class Splitter {"
                    + " public String head(String text, int width, net.minecraft.network.chat.Style style) {"
                    + "  return text.length() > width ? text.substring(0, width) : text; } }");
            GAME.put("net.minecraft.client.StringSplitter", "package net.minecraft.client; public class StringSplitter {"
                    + " public java.util.List<String> splitLines(String text, int width, net.minecraft.network.chat.Style style) {"
                    + "  return java.util.Arrays.asList(text.split(\"\\n\")); } }");
            GAME.put("net.minecraft.util.FormattedCharSequence", "package net.minecraft.util; public interface FormattedCharSequence {"
                    + " String said(); static FormattedCharSequence forward(String text, net.minecraft.network.chat.Style style) {"
                    + "  return () -> text; } }");
            GAME.put("net.minecraft.network.chat.Component", "package net.minecraft.network.chat;"
                    + "import java.util.Optional; public interface Component extends FormattedText { String getContents();"
                    + " default <T> Optional<T> visit(ContentConsumer<T> to) { return to.accept(getContents()); }"
                    + " default <T> Optional<T> visit(StyledContentConsumer<T> to, Style style) {"
                    + "  return to.accept(style, getContents()); } }");
            GAME.put("net.minecraft.network.chat.Style", "package net.minecraft.network.chat; public class Style {}");
            GAME.put("net.minecraft.network.chat.FormattedText", "package net.minecraft.network.chat;"
                    + "import java.util.Optional; public interface FormattedText {"
                    + " interface ContentConsumer<T> { Optional<T> accept(String text); }"
                    + " interface StyledContentConsumer<T> { Optional<T> accept(Style style, String text); }"
                    + " <T> Optional<T> visit(ContentConsumer<T> to);"
                    + " <T> Optional<T> visit(StyledContentConsumer<T> to, Style style);"
                    + " default String getString() { StringBuilder all = new StringBuilder();"
                    + "  visit(part -> { all.append(part); return Optional.empty(); }); return all.toString(); }"
                    + " static FormattedText of(String text) { return new FormattedText() {"
                    + "  public <T> Optional<T> visit(ContentConsumer<T> to) { return to.accept(text); }"
                    + "  public <T> Optional<T> visit(StyledContentConsumer<T> to, Style style) { return to.accept(style, text); } }; } }");
            GAME.put("net.minecraft.network.chat.contents.LiteralContents", "package net.minecraft.network.chat.contents;"
                    + "import net.minecraft.network.chat.*; import java.util.Optional;"
                    + "public class LiteralContents implements FormattedText { private final String text;"
                    + " public LiteralContents(String text) { this.text = text; }"
                    + " public <T> Optional<T> visit(ContentConsumer<T> to) { return to.accept(text); }"
                    + " public <T> Optional<T> visit(StyledContentConsumer<T> to, Style style) { return to.accept(style, text); } }");
            GAME.put("net.minecraft.locale.Language", "package net.minecraft.locale; public abstract class Language {"
                    + " private static Language on; public static void inject(Language language) { on = language; }"
                    + " public static Language getInstance() { return on; }"
                    + " public String getOrDefault(String key) { return getOrDefault(key, key); }"
                    + " public abstract String getOrDefault(String key, String otherwise); }");
            GAME.put("net.minecraft.client.resources.language.ClientLanguage",
                    "package net.minecraft.client.resources.language; import java.util.Map;"
                    + "public class ClientLanguage extends net.minecraft.locale.Language {"
                    + " final Map<String, String> rows; private final boolean rightToLeft;"
                    + " public ClientLanguage(Map<String, String> rows, boolean rightToLeft) {"
                    + "  this.rows = rows; this.rightToLeft = rightToLeft; }"
                    + " private static int times;"
                    + " public static ClientLanguage loadFrom(net.minecraft.server.packs.resources.ResourceManager from,"
                    + "   java.util.List<String> codes, boolean rightToLeft) {"
                    + "  Map<String, String> rows = new java.util.HashMap<>(); if (codes.contains(\"ko_kr\"))"
                    + "   rows.put(\"moru.create." + SourceHash.hex("Quit") + "\", \"읽음 \" + ++times);"
                    + "  return new ClientLanguage(rows, rightToLeft); }"
                    + " public String getOrDefault(String key, String otherwise) { return rows.getOrDefault(key, otherwise); } }");
            // Not the game's, but a mod's.
            GAME.put("net.minecraft.client.resources.language.Levels", "package net.minecraft.client.resources.language;"
                    + "public class Levels extends net.minecraft.locale.Language { private final net.minecraft.locale.Language inner;"
                    + " Levels(net.minecraft.locale.Language inner) { this.inner = inner; }"
                    + " public static void show() { net.minecraft.locale.Language on = getInstance(); inject(new Levels(on) {"
                    + "  public String getOrDefault(String key) { return on == null ? key : super.getOrDefault(key); } }); }"
                    + " public String getOrDefault(String key, String otherwise) {"
                    + "  return key.startsWith(\"level.\") ? key.substring(6) : inner.getOrDefault(key, otherwise); } }");
            GAME.put("net.minecraft.client.resources.language.I18n", "package net.minecraft.client.resources.language;"
                    + "public class I18n { private static net.minecraft.locale.Language language;"
                    + " static void setLanguage(net.minecraft.locale.Language to) { language = to; } }");
            GAME.put("net.minecraft.server.packs.resources.ResourceManager",
                    "package net.minecraft.server.packs.resources; public interface ResourceManager {}");
            GAME.put("net.minecraft.client.resources.language.LanguageManager",
                    "package net.minecraft.client.resources.language;"
                    + "public class LanguageManager {"
                    + " public void onResourceManagerReload(net.minecraft.server.packs.resources.ResourceManager from) {"
                    + "  ClientLanguage read = ClientLanguage.loadFrom(from, java.util.Arrays.asList(\"en_us\", \"ko_kr\"), false);"
                    // Some mods have a mixin here.
                    + "  read.rows.put(\"another.mod\", \"From another mod\");"
                    + "  net.minecraft.locale.Language.inject(read); } }");
            GAME.put("net.minecraft.client.gui.components.EditBox", "package net.minecraft.client.gui.components;"
                    + "public class EditBox { public String value; public void setValue(String value) { this.value = value; } }");
            GAME.put("org.apache.commons.lang3.StringUtils", "package org.apache.commons.lang3; public class StringUtils {"
                    + " public static String replace(String text, String sought, String by) { return text.replace(sought, by); } }");
            GAME.put("mcjty.theoneprobe.apiimpl.client.ElementTextRender", "package mcjty.theoneprobe.apiimpl.client;"
                    + "public class ElementTextRender { public static String stylify(String text) {"
                    + " return org.apache.commons.lang3.StringUtils.replace(text, \"{=n=}\", \"*\"); } }");
            GAME.put("net.minecraft.client.Minecraft", "package net.minecraft.client;"
                    + "public class Minecraft implements java.util.concurrent.Executor {"
                    + " public void execute(Runnable task) { task.run(); } }");
        }

        private final int release;
        private final Rewriting rewriting;
        private final Map<String, byte[]> classes = new HashMap<>();
        private int runs;

        /** The version of the mod's classes; 0 for that of the game's. */
        private final int version;

        Loaded(int release) {
            this(release, 0);
        }

        Loaded(int release, int version) {
            super(TextInCodeTest.class.getClassLoader());
            this.release = release;
            this.version = version;
            ClassRewriter rewriter =
                    TextInCode.start(new Game(Loader.FORGE, "1.20.1", Paths.get("."), LOG), Collections::emptyMap);
            rewriting = new Rewriting(Collections.singletonList(rewriter), type -> {
                String folder = type.substring(0, type.indexOf('/'));
                return folder.equals("net") ? null : folder;
            }, LOG);
            classes.putAll(Sources.compile(release, GAME));
        }

        String run(String code) throws Exception {
            return run("create", code);
        }

        /** Runs {@code code} as one of {@code mod}'s. @return what it drew last */
        @SuppressWarnings("unchecked")
        String run(String mod, String code) throws Exception {
            String name = mod + ".Code" + runs++;
            Map<String, String> sources = new HashMap<>(GAME);
            sources.put(name, "package " + mod + "; import net.minecraft.network.chat.FormattedText;"
                    + "public class " + name.substring(mod.length() + 1) + " implements java.util.function.Supplier<String> {"
                    + " static class Literal extends net.minecraft.network.chat.contents.LiteralContents {"
                    + "  Literal(String text) { super(text); } }"
                    + " static class Text { static FormattedText of(String text) { return FormattedText.of(text); } }"
                    + " public String get() {"
                    + "  net.minecraft.client.gui.Font font = new net.minecraft.client.gui.Font(); " + code
                    + "  return font.last; } }");
            Sources.compile(release, sources).forEach(classes::putIfAbsent);
            return ((Supplier<String>) loadClass(name).getDeclaredConstructor().newInstance()).get();
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] type = classes.get(name);
            if (type == null) {
                throw new ClassNotFoundException(name);
            }
            if (version != 0 && !name.startsWith("net.")) {
                type[7] = (byte) version;
            }
            byte[] changed = rewriting.rewrite(name.replace('.', '/'), type);
            return defineClass(name, changed, 0, changed.length);
        }
    }
}
