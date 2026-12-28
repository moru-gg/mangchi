package gg.moru.mangchi.modlauncher;

import gg.moru.mangchi.hook.Origins;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Whose a class is as long as Forge doesn't use Java's modules, which is until 1.16.5. Two jars may have the same
 * package there, and the game takes a class from the first that has it.
 */
final class Jars implements Origins {
    /** What each mod is in, by its id and in the order the game looks through them. */
    private final Map<String, Object> files;
    /** The ids of the mods that have something in a folder. */
    private volatile Map<String, List<String>> mods;

    Jars(Map<String, Object> files) {
        this.files = files;
    }

    @Override
    public String modOf(String type) {
        Map<String, List<String>> known = mods;
        if (known == null) {
            known = read();
            mods = known;
        }
        List<String> sharing = known.getOrDefault(folder(type), Collections.emptyList());
        for (String mod : sharing) {
            if (sharing.size() == 1 || has(files.get(mod), type)) {
                return mod;
            }
        }
        return null;
    }

    private static String folder(String file) {
        return file.substring(0, file.lastIndexOf('/') + 1);
    }

    private static boolean has(Object file, String type) {
        try {
            Object path = file.getClass().getMethod("findResource", String.class).invoke(file, type + ".class");
            return Files.exists((Path) path);
        } catch (ReflectiveOperationException otherLoader) {
            throw new IllegalStateException(otherLoader);
        }
    }

    private Map<String, List<String>> read() {
        Map<String, List<String>> found = new HashMap<>();
        files.forEach((mod, file) -> {
            Set<String> folders = new HashSet<>();
            try (ZipFile jar = new ZipFile(((Path) Fml.call(file, "getFilePath")).toFile())) {
                for (Enumeration<? extends ZipEntry> all = jar.entries(); all.hasMoreElements(); ) {
                    String name = all.nextElement().getName();
                    if (name.endsWith(".class")) {
                        folders.add(folder(name));
                    }
                }
            } catch (IOException noJar) {
                return;
            } catch (ReflectiveOperationException otherLoader) {
                throw new IllegalStateException(otherLoader);
            }
            folders.forEach(folder -> found.computeIfAbsent(folder, unknown -> new ArrayList<>(1)).add(mod));
        });
        return found;
    }
}
