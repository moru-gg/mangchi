package gg.moru.mangchi.modlauncher;

import gg.moru.mangchi.hook.GameLog;
import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.stream.Stream;

/**
 * What a loader shows of us in its list of mods. The jar itself is no mod to it, so a folder in the jar is:
 * one that has nothing but our name, a picture, and what the loader wants to know.
 */
final class Listing {
    private Listing() {}

    /** @return the folder; nothing on a server, and when something is wrong with it */
    static Stream<Path> of(String loader, String file) {
        try {
            if (!Fml.find().isClient()) {
                return Stream.empty();
            }
            URL found = Listing.class.getResource("/META-INF/" + loader + "/mangchi.jar/META-INF/" + file);
            return Stream.of(Paths.get(found.toURI()).getParent().getParent());
        } catch (Throwable problem) {
            isLost(problem);
            return Stream.empty();
        }
    }

    static void isLost(Throwable problem) {
        new GameLog().warn("not in the list of mods", problem);
    }
}
