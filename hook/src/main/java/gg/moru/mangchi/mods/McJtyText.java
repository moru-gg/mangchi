package gg.moru.mangchi.mods;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.text.Drawn;
import gg.moru.mangchi.text.Written;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/** Called by McJtyLib where it reads a screen from its file, and where it asks for the tooltip to draw. */
public final class McJtyText {
    private static volatile Log log;

    private McJtyText() {}

    static void start(Log log) {
        McJtyText.log = log;
    }

    /**
     * What a screen's file says is as good as written in the mod's code.
     *
     * @param file {@code xnet:gui/router.gui}
     * @param reader gets each command of the file, with all that are in it
     */
    public static Consumer<Object> screen(Object file, Consumer<Object> reader) {
        String mod = file.toString().split(":")[0];
        return command -> {
            try {
                mark(mod, command);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError problem) {
                log.warn("the screens of " + mod + " stay in English", problem);
            }
            reader.accept(command);
        };
    }

    @SuppressWarnings("unchecked")
    private static void mark(String mod, Object command) throws ReflectiveOperationException {
        ((List<Object>) ask(command, "getParameters"))
                .replaceAll(said -> said instanceof String ? Written.of(mod, (String) said) : said);
        for (Object inner : (List<Object>) ask(command, "getGuiCommands")) {
            mark(mod, inner);
        }
    }

    private static Object ask(Object command, String method) throws ReflectiveOperationException {
        return command.getClass().getMethod(method).invoke(command);
    }

    public static List<String> tooltip(List<String> lines) {
        if (lines == null) {
            return null;
        }
        List<String> shown = Drawn.lines(lines);
        return Arrays.equals(pictures(lines), pictures(shown)) ? shown : lines;
    }

    /**
     * McJtyLib puts a picture of an item where a tooltip has {@code @0}, and ends the game over an {@code @} with
     * nothing it knows behind it.
     */
    private static char[] pictures(List<String> lines) {
        StringBuilder found = new StringBuilder();
        for (String line : lines) {
            for (int at = line == null ? -1 : line.indexOf('@'); at >= 0; at = line.indexOf('@', at + 2)) {
                found.append(at + 1 < line.length() ? line.charAt(at + 1) : '\n');
            }
        }
        char[] pictures = found.toString().toCharArray();
        Arrays.sort(pictures);
        return pictures;
    }
}
