package gg.moru.mangchi.neoforge;

import gg.moru.mangchi.hook.Origins;
import java.io.IOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.neoforged.fml.jarcontents.JarContents;
import net.neoforged.fml.loading.LoadingModList;

/** Tells whose a class is by its package. Java's modules let no two jars share one. */
final class ModPackages implements Origins {
    private static final class Jar {
        final String mod;
        final JarContents files;

        Jar(String mod, JarContents files) {
            this.mod = mod;
            this.files = files;
        }
    }

    private final Map<String, Jar> jars = new HashMap<>();

    ModPackages(LoadingModList all) throws ReflectiveOperationException {
        for (Object info : all.getModFiles()) {
            List<?> own = (List<?>) ask(info, "getMods");
            String id = own.isEmpty() ? "minecraft" : (String) ask(own.get(0), "getModId");
            if (!id.equals("minecraft")) {
                Object file = ask(info, "getFile");
                Jar jar = new Jar(id, (JarContents) ask(file, "getContents"));
                for (Object name : (Collection<?>) ask(ask(file, "getModuleDescriptor"), "packages")) {
                    jars.put(((String) name).replace('.', '/'), jar);
                }
            }
        }
    }

    private static Object ask(Object of, String method) throws ReflectiveOperationException {
        return of.getClass().getMethod(method).invoke(of);
    }

    private Jar jarOf(String type) {
        int end = type.lastIndexOf('/');
        return end < 0 ? null : jars.get(type.substring(0, end));
    }

    @Override
    public String modOf(String type) {
        Jar jar = jarOf(type);
        return jar == null ? null : jar.mod;
    }

    /** A class as its mod brings it; null for one that is no mod's. */
    byte[] read(String type) throws IOException {
        Jar jar = jarOf(type);
        return jar == null ? null : jar.files.readFile(type + ".class");
    }
}
