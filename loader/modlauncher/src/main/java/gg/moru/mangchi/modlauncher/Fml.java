package gg.moru.mangchi.modlauncher;

import cpw.mods.jarhandling.SecureJar;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.hook.LoaderJar;
import gg.moru.mangchi.hook.Origins;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Forge's mod loader and NeoForge's, which is the same under another package. NeoForge took the new one
 * after 1.20.1.
 */
final class Fml implements Origins {
    final Loader loader;
    private final Class<?> fmlLoader;
    private final Class<?> modList;
    private volatile Map<String, String> packages;

    private Fml(Loader loader, Class<?> fmlLoader, Class<?> modList) {
        this.loader = loader;
        this.fmlLoader = fmlLoader;
        this.modList = modList;
    }

    static Fml find() throws ClassNotFoundException {
        try {
            return in("net.neoforged.fml.loading.", Loader.NEOFORGE);
        } catch (ClassNotFoundException older) {
            return in("net.minecraftforge.fml.loading.", Loader.FORGE);
        }
    }

    private static Fml in(String folder, Loader loader) throws ClassNotFoundException {
        return new Fml(loader, Class.forName(folder + "FMLLoader"), Class.forName(folder + "LoadingModList"));
    }

    boolean isClient() throws ReflectiveOperationException {
        Object side = fmlLoader.getMethod("getDist").invoke(null);
        return (Boolean) call(side, "isClient");
    }

    String gameVersion() throws ReflectiveOperationException {
        return version("mcVersion");
    }

    private String version(String of) throws ReflectiveOperationException {
        try {
            return (String) call(fmlLoader.getMethod("versionInfo").invoke(null), of);
        } catch (NoSuchMethodException older) {
            // Until 1.16.5 it keeps that to itself.
            Field version = fmlLoader.getDeclaredField(of);
            version.setAccessible(true);
            return (String) version.get(null);
        }
    }

    /** The loader itself, for the texts in it; null when it is not where launchers put it. */
    Path jar() throws ReflectiveOperationException {
        if (loader == Loader.NEOFORGE) {
            return LoaderJar.find("net/neoforged/neoforge", version("neoForgeVersion"));
        }
        String group;
        try {
            group = version("forgeGroup").replace('.', '/');
        } catch (NoSuchFieldException first) {
            // The NeoForge of 1.20.1 is Forge by all its names but this one.
            group = "net/neoforged";
        }
        return LoaderJar.find(group + "/forge", gameVersion() + "-" + version("forgeVersion"));
    }

    /** Whether mods are modules of Java, as they have been since 1.17. */
    static boolean hasModules() {
        try {
            Class.forName("cpw.mods.jarhandling.SecureJar");
            return true;
        } catch (ClassNotFoundException older) {
            return false;
        }
    }

    /** Tells whose a class is. */
    Origins origins() throws ReflectiveOperationException {
        return hasModules() ? this : new Jars(files());
    }

    /** What each mod is in, by its id and in the order the game looks through them. */
    private Map<String, Object> files() throws ReflectiveOperationException {
        Map<String, Object> found = new LinkedHashMap<>();
        for (Object file : (List<?>) call(modList.getMethod("get").invoke(null), "getModFiles")) {
            List<?> mods = (List<?>) call(file, "getMods");
            String id = mods.isEmpty() ? "minecraft" : (String) call(mods.get(0), "getModId");
            if (!id.equals("minecraft")) {
                found.put(id, call(file, "getFile"));
            }
        }
        return found;
    }

    @Override
    public String modOf(String type) {
        Map<String, String> known = packages;
        if (known == null) {
            known = readPackages();
            packages = known;
        }
        int end = type.lastIndexOf('/');
        return end < 0 ? null : known.get(type.substring(0, end).replace('/', '.'));
    }

    /** Java's modules let no two jars share a package, so a package has one mod. */
    private Map<String, String> readPackages() {
        Map<String, String> found = new HashMap<>();
        try {
            for (Map.Entry<String, Object> file : files().entrySet()) {
                for (Object name : packagesOf(call(file.getValue(), "getSecureJar"))) {
                    found.put((String) name, file.getKey());
                }
            }
        } catch (ReflectiveOperationException unknownLoader) {
            throw new IllegalStateException(unknownLoader);
        }
        return found;
    }

    private static Collection<?> packagesOf(Object jar) throws ReflectiveOperationException {
        Method provider;
        try {
            provider = SecureJar.class.getMethod("moduleDataProvider");
        } catch (NoSuchMethodException until1182) {
            return (Collection<?>) SecureJar.class.getMethod("getPackages").invoke(jar);
        }
        Object descriptor = SecureJar.ModuleDataProvider.class.getMethod("descriptor").invoke(provider.invoke(jar));
        return (Collection<?>) call(descriptor, "packages");
    }

    static Object call(Object target, String method) throws ReflectiveOperationException {
        return target.getClass().getMethod(method).invoke(target);
    }
}
