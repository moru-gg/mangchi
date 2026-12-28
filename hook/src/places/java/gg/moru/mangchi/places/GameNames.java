package gg.moru.mangchi.places;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.commons.Remapper;

/**
 * Gives the game's classes the names a loader runs them by. A list knows a member only in the class that had it first,
 * while the game's code names it by whichever class it has at hand.
 */
final class GameNames extends Remapper {
    private static final class Named {
        String name;
        final Map<String, String> members = new HashMap<>();
    }

    private final Map<String, Named> classes = new HashMap<>();
    private final Map<String, String> hidden = new HashMap<>();
    private final Function<String, ClassReader> game;

    /** @param list {@code c hidden name}, and behind it {@code m hidden(desc)ret name} and {@code f hidden name} */
    @SuppressWarnings("deprecation")
    GameNames(Path list, Function<String, ClassReader> game) throws IOException {
        this.game = game;
        Named last = null;
        for (String line : Files.readAllLines(list)) {
            String[] words = line.split(" ");
            if (words[0].equals("c")) {
                last = new Named();
                last.name = words[2];
                classes.put(words[1], last);
                hidden.put(words[2], words[1]);
            } else {
                last.members.put(words[1], words[2]);
            }
        }
    }

    /** What the jar calls a class that is {@code type} at run time. */
    String hidden(String type) {
        return hidden.getOrDefault(type, type);
    }

    @Override
    public String map(String type) {
        Named known = classes.get(type);
        return known == null ? type : known.name;
    }

    private String member(String owner, String key) {
        for (String type = owner; type != null; ) {
            Named known = classes.get(type);
            String name = known == null ? null : known.members.get(key);
            if (name != null) {
                return name;
            }
            ClassReader reader = classes.isEmpty() || type.startsWith("java/") || type.startsWith("[") ? null : game.apply(type);
            if (reader == null) {
                return null;
            }
            for (String face : reader.getInterfaces()) {
                String above = member(face, key);
                if (above != null) {
                    return above;
                }
            }
            type = reader.getSuperName();
        }
        return null;
    }

    @Override
    public String mapMethodName(String owner, String name, String desc) {
        String known = name.startsWith("<") ? null : member(owner, name + desc);
        return known == null ? name : known;
    }

    @Override
    public String mapFieldName(String owner, String name, String desc) {
        String known = member(owner, name);
        return known == null ? name : known;
    }
}
