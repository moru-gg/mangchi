package gg.moru.mangchi.fabric;

import gg.moru.mangchi.hook.Origins;
import java.io.ByteArrayOutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

/** Finds a class's jar by its address, and the mod by its jar. */
final class KnotOrigins implements Origins {
    private static final String NOBODY = "";
    /** What both loaders list as mods beside the real ones. */
    private static final List<String> NOT_MODS =
            Arrays.asList("minecraft", "java", "fabricloader", "quilt_loader");

    private final Map<String, String> mods = new HashMap<>();
    private final Map<String, String> packages = new ConcurrentHashMap<>();

    KnotOrigins(FabricLoader loader) {
        for (ModContainer mod : loader.getAllMods()) {
            String id = mod.getMetadata().getId();
            if (NOT_MODS.contains(id)) {
                continue;
            }
            for (Path root : mod.getRootPaths()) {
                mods.put(plain(root.toUri().toString()), id);
            }
        }
    }

    @Override
    public String modOf(String type) {
        // Two mods do not share a package, or each would load the other's classes.
        String folder = type.substring(0, type.lastIndexOf('/') + 1);
        String id = packages.computeIfAbsent(folder, unknown -> find(type));
        return id.equals(NOBODY) ? null : id;
    }

    private String find(String type) {
        String file = type + ".class";
        URL address = KnotOrigins.class.getClassLoader().getResource(file);
        if (address == null || !address.toString().endsWith(file)) {
            return NOBODY;
        }
        String root = address.toString().substring(0, address.toString().length() - file.length());
        return mods.getOrDefault(plain(root), NOBODY);
    }

    /**
     * Java writes the same file as {@code file:/} and {@code file:///}, and letters outside of ASCII, brackets
     * and spaces as they are or as {@code %} and their bytes.
     */
    static String plain(String address) {
        String plain = address.replace("file:///", "file:/");
        if (plain.indexOf('%') < 0) {
            return plain;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(plain.length());
        byte[] from = plain.getBytes(StandardCharsets.UTF_8);
        for (int at = 0; at < from.length; at++) {
            int high = at + 2 < from.length && from[at] == '%' ? Character.digit(from[at + 1], 16) : -1;
            int low = high < 0 ? -1 : Character.digit(from[at + 2], 16);
            bytes.write(low < 0 ? from[at] : high << 4 | low);
            at += low < 0 ? 0 : 2;
        }
        return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
    }
}
