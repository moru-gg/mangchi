package gg.moru.mangchi.modpack;

import gg.moru.mangchi.core.JsonText;
import gg.moru.mangchi.core.MenuText;
import gg.moru.mangchi.text.Drawn;
import gg.moru.mangchi.text.GameLanguage;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.UnaryOperator;

/** Called by FancyMenu's classes where they take what a layout says to draw it, most of them for every frame. */
public final class MenuTexts {
    /** A layout has few texts, but some of them come with a value in them that is always another. */
    private static final int MOST = 1000;
    private static final Map<String, String> LABELS = new ConcurrentHashMap<>();
    private static final Map<String, String> MARKDOWN = new ConcurrentHashMap<>();

    private MenuTexts() {}

    static void start() {
        GameLanguage.whenUsed(() -> {
            LABELS.clear();
            MARKDOWN.clear();
        });
    }

    /** Of a button, a tooltip or a title; the first may be JSON. */
    public static String label(String text) {
        return known(LABELS, text, label -> JsonText.translated(label, said -> shown(said, MenuText::translated)));
    }

    /** What an element says, or a line of a file that it has picked by chance. */
    public static String markdown(String text) {
        return known(MARKDOWN, text, lines -> shown(lines, MenuText::translatedMarkdown));
    }

    /** What a person has made of the whole text; the app has translated its pieces. */
    private static String shown(String text, BiFunction<String, UnaryOperator<String>, String> pieces) {
        String lines = MenuText.lines(text);
        String shown = Drawn.shown(lines);
        return shown.equals(lines) ? pieces.apply(text, Drawn::shown) : shown;
    }

    private static String known(Map<String, String> texts, String text, UnaryOperator<String> translate) {
        if (text == null) {
            return null;
        }
        String known = texts.get(text);
        if (known == null) {
            known = translate.apply(text);
            if (texts.size() >= MOST) {
                texts.clear();
            }
            texts.put(text, known);
        }
        return known;
    }
}
