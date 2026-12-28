package gg.moru.mangchi.launchwrapper;

import gg.moru.mangchi.hook.Origins;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import net.minecraftforge.fml.common.ModContainer;

/** Finds a class's jar by its address, and the mod by what the jar says about itself. */
final class LaunchOrigins implements Origins {
    private static final String NOBODY = "";
    /** A jar may have several mods. Whoever looks for its texts gives them to the first one, too. */
    private static final Pattern ID = Pattern.compile("\"modid\"\\s*:\\s*\"([^\"]+)\"");

    private final URLClassLoader loader;
    private final Map<String, String> packages = new ConcurrentHashMap<>();
    /** By the address of their jar; null until Forge has looked at the mods. */
    private volatile Map<String, String> mods;

    LaunchOrigins(URLClassLoader loader) {
        this.loader = loader;
    }

    /** Forge knows all mods now, also those whose jar has nothing to say. */
    void found(Iterable<? extends ModContainer> all) throws MalformedURLException {
        Map<String, String> ids = new HashMap<>();
        for (ModContainer mod : all) {
            File jar = mod.getSource();
            if (jar != null) {
                ids.putIfAbsent(jar.toURI().toURL().toString(), mod.getModId());
            }
        }
        mods = ids;
    }

    @Override
    public String modOf(String type) {
        // The game's, and Forge's, which has a jar like a mod's.
        if (type.startsWith("net/minecraft/") || type.startsWith("net/minecraftforge/")) {
            return null;
        }
        // Two mods do not share a package, or each would load the other's classes.
        String folder = type.substring(0, type.lastIndexOf('/') + 1);
        String id = packages.get(folder);
        if (id == null) {
            id = find(type);
            if (id == null) {
                return null;
            }
            packages.put(folder, id);
        }
        return id.equals(NOBODY) ? null : id;
    }

    /** Null for what nobody can tell yet. */
    private String find(String type) {
        URL address = loader.findResource(type + ".class");
        try {
            URLConnection file = address == null ? null : address.openConnection();
            if (!(file instanceof JarURLConnection)) {
                return NOBODY;
            }
            String declared = declared(((JarURLConnection) file).getJarFile());
            if (declared != null) {
                return declared;
            }
            Map<String, String> known = mods;
            return known == null ? null : known.getOrDefault(((JarURLConnection) file).getJarFileURL().toString(), NOBODY);
        } catch (IOException unreadable) {
            return NOBODY;
        }
    }

    /** The class loader goes on with this jar, so nobody may close it. */
    private static String declared(JarFile jar) throws IOException {
        ZipEntry about = jar.getEntry("mcmod.info");
        if (about == null) {
            return null;
        }
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        try (InputStream in = jar.getInputStream(about)) {
            byte[] buffer = new byte[4096];
            for (int count; (count = in.read(buffer)) >= 0; ) {
                text.write(buffer, 0, count);
            }
        }
        Matcher id = ID.matcher(new String(text.toByteArray(), StandardCharsets.UTF_8));
        return id.find() ? id.group(1) : null;
    }
}
