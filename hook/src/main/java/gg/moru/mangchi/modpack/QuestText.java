package gg.moru.mangchi.modpack;

import gg.moru.mangchi.core.JsonText;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.text.Drawn;
import gg.moru.mangchi.text.English;
import gg.moru.mangchi.text.GameLanguage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Called by the classes of FTB Quests where a line of a quest becomes something to draw. The lines it has stay
 * what they are, and with them all it edits, saves and sends.
 */
public final class QuestText {
    private static final Pattern KEY = Pattern.compile("\\{([\\w.-]+)}");

    /** Threads that make something to keep of a line. */
    private static final ThreadLocal<Boolean> WRITES = new ThreadLocal<>();
    private static volatile Log log;
    private static volatile Object book;
    private static volatile boolean isOn = true;

    private QuestText() {}

    /** Whether quests are translated. Seen after {@link GameLanguage#useAgain}. */
    public static void show(boolean isOn) {
        QuestText.isOn = isOn;
    }

    static void start(Log log) {
        QuestText.log = log;
        GameLanguage.whenUsed(QuestText::follow);
    }

    /** Another language is on, and the book keeps what its lines became. */
    private static void follow() {
        Object known = book;
        if (known == null) {
            return;
        }
        try {
            Object open = Names.type("ftblibrary-screens", known)
                    .getMethod("getCurrentGuiAs", Class.class).invoke(null, Names.type("ftbquests-screen", known));
            // Its refreshGui would close the quest somebody is reading, and in 1.18 whatever else is open.
            call(known, "clearCachedData");
            if (open != null) {
                refresh(open, "ChapterPanel");
                refresh(open, "QuestPanel");
                refresh(open, "ViewQuestPanel");
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError problem) {
            log.warn("the quest book says what it said before", problem);
        }
    }

    private static void call(Object of, String method) throws ReflectiveOperationException {
        of.getClass().getMethod(method).invoke(of);
    }

    /** @param part of the screen, which has a method for it since 1.20 and before that only the part itself */
    private static void refresh(Object screen, String part) throws ReflectiveOperationException {
        try {
            call(screen, "refresh" + part);
        } catch (NoSuchMethodException old) {
            String field = Character.toLowerCase(part.charAt(0)) + part.substring(1);
            call(screen.getClass().getField(field).get(screen), "refreshWidgets");
        }
    }

    /** The quests of the world somebody is in are here. */
    public static void opened(Object book) {
        QuestText.book = book;
    }

    public static String shown(String line) {
        // In a world of one's own the server has the quests too, for its scripts and commands.
        if (WRITES.get() != null || Thread.currentThread().getName().equals("Server thread")) {
            return line;
        }
        return isOn ? JsonText.translated(line, Drawn::shown) : inEnglish(line);
    }

    /** Some modpacks have the lines of their quests in language files, and a quest has only the key: {@code {act_1.title}}. */
    private static String inEnglish(String line) {
        Matcher key = KEY.matcher(line);
        StringBuffer all = new StringBuffer();
        while (key.find()) {
            String text = English.text(key.group(1));
            key.appendReplacement(all, Matcher.quoteReplacement(text == null ? key.group() : text));
        }
        return key.appendTail(all).toString();
    }

    public static List<String> shown(List<String> lines) {
        List<String> shown = new ArrayList<>(lines.size());
        for (String line : lines) {
            shown.add(shown(line));
        }
        return shown;
    }

    /**
     * A description that is translated as one text, with its paragraphs at other places. It comes in as many
     * lines as before, for by them the book tells the pages.
     */
    public static List<String> description(List<String> lines) {
        if (!isOn) {
            return lines;
        }
        String whole = String.join("\n", lines);
        String shown = shown(whole);
        if (shown.equals(whole)) {
            return lines;
        }
        List<String> parts = new ArrayList<>(Arrays.asList(shown.split("\n", lines.size())));
        while (parts.size() < lines.size()) {
            parts.add("");
        }
        return parts;
    }

    /**
     * What FTB Quests makes of a line from here to {@link #written}, it keeps.
     *
     * @param table if it is the title of one, which knows its title as it was shown
     */
    public static void writing(Object table) {
        WRITES.set(true);
        forget(table);
    }

    public static void written(Object table) {
        WRITES.remove();
        forget(table);
    }

    private static void forget(Object table) {
        try {
            if (table != null) {
                call(table, "clearCachedData");
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError problem) {
            log.warn("a loot crate may be named after a translated title", problem);
        }
    }
}
