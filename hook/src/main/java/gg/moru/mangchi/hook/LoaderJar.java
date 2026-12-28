package gg.moru.mangchi.hook;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Forge or NeoForge itself, which has texts of its own, and the names of tags. It lies among a launcher's libraries. */
public final class LoaderJar {
    private LoaderJar() {}

    /**
     * @param group as a folder: {@code net/neoforged/neoforge}
     * @return null when it is not where launchers put it
     */
    public static Path find(String group, String version) {
        Path libraries = libraries();
        if (libraries == null) {
            return null;
        }
        String name = group.substring(group.lastIndexOf('/') + 1);
        Path jar = libraries.resolve(group).resolve(version).resolve(name + "-" + version + "-universal.jar");
        return Files.isRegularFile(jar) ? jar : null;
    }

    private static Path libraries() {
        String told = System.getProperty("libraryDirectory");
        if (told != null) {
            return Paths.get(told);
        }
        // Forge doesn't need it in 1.16.5, nor from 1.20.4 on.
        for (String file : System.getProperty("java.class.path").split(File.pathSeparator)) {
            int end = file.replace('\\', '/').indexOf("/net/minecraftforge/");
            if (end > 0) {
                return Paths.get(file.substring(0, end));
            }
        }
        return null;
    }
}
