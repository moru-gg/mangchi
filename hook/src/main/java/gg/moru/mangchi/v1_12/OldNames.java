package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.text.Drawn;
import gg.moru.mangchi.text.EnglishNames;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** What {@link EnglishNames} does, until 1.12: there a name is a string, which an item makes in its own way. */
public final class OldNames {
    private static final String GRAY = "\u00a77";
    private static volatile Log log;
    private static volatile Method name;
    private static volatile boolean isOff;

    private OldNames() {}

    static void start(Log log) {
        OldNames.log = log;
    }

    /**
     * Called by the game.
     *
     * @param lines what it says about {@code item}, the name first
     */
    public static List<String> below(List<String> lines, Object item) {
        Function<String, ?> english = isOff ? null : EnglishNames.english();
        if (english == null || lines.isEmpty()) {
            return lines;
        }
        try {
            if (name == null) {
                name = Members.method(item.getClass(), "old-item.name");
            }
            String original = ((OldRows) english).during(() -> (String) name.invoke(item));
            if (original.equals(Drawn.text((String) name.invoke(item)))) {
                return lines;
            }
            List<String> more = new ArrayList<>(lines);
            more.add(1, GRAY + original);
            return more;
        } catch (Exception problem) {
            isOff = true;
            log.warn("items have no English names", problem);
            return lines;
        }
    }
}
