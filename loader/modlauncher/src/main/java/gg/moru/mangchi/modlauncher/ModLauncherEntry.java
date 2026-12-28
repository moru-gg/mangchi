package gg.moru.mangchi.modlauncher;

import cpw.mods.modlauncher.api.IEnvironment;
import cpw.mods.modlauncher.api.ITransformationService;
import cpw.mods.modlauncher.api.ITransformer;
import gg.moru.mangchi.core.About;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.GameLog;
import java.io.File;
import java.net.URL;
import java.nio.file.Path;
import java.util.AbstractMap.SimpleImmutableEntry;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The way into Forge and NeoForge as long as they start through ModLauncher. A jar in {@code mods} with
 * this service is not looked at as a mod, so it needs no mods.toml and gets no complaint about it.
 *
 * <p>Until 1.16.5 ModLauncher keeps such a jar in a class loader of its own, where the game's classes would not find
 * what we put into them. But it asks what the game's class loader should find besides the mods. So that one loads all
 * of ours for itself, and only the way in stays out here. Forge's list of mods is without us there: it would take
 * somebody who finds mods for it, and other mods stop at one they don't know.
 */
public final class ModLauncherEntry implements ITransformationService {
    private final Log log = new GameLog();
    private final boolean isOutside = !Fml.hasModules();
    private IEnvironment environment;

    @Override
    public String name() {
        return About.ID;
    }

    @Override
    public void onLoad(IEnvironment environment, Set<String> otherServices) {}

    @Override
    public void initialize(IEnvironment environment) {
        this.environment = environment;
    }

    /** Has to be here until 1.16.5. */
    public List<Map.Entry<String, Path>> runScan(IEnvironment environment) {
        return Collections.emptyList();
    }

    /** Asked for when all mods are found and before any of their classes is loaded. */
    @Override
    @SuppressWarnings("rawtypes")
    public List<ITransformer> transformers() {
        try {
            if (Fml.find().isClient()) {
                Path folder = environment.getProperty(IEnvironment.Keys.GAMEDIR.get()).get();
                LastPlugin.show(isOutside ? new LastPlugin(folder, log) : new LastPlugin(Inside.start(folder)));
            }
        } catch (Throwable problem) {
            log.warn("stays out of this start", problem);
        }
        return Collections.emptyList();
    }

    /** Newer ones ask too, but have us among the parents of the game's class loader. */
    public Map.Entry<Set<String>, Supplier<Function<String, Optional<URL>>>> additionalClassesLocator() {
        return isOutside ? found(Collections.singleton(About.PACKAGE + ".")) : null;
    }

    /** All that is no class, each by its name. */
    public Map.Entry<Set<String>, Supplier<Function<String, Optional<URL>>>> additionalResourcesLocator() {
        if (!isOutside) {
            return null;
        }
        String folder = About.PACKAGE.replace('.', '/') + "/";
        String services = "META-INF/services/" + About.PACKAGE + ".";
        try (ZipFile jar = new ZipFile(new File(getClass().getProtectionDomain().getCodeSource().getLocation().toURI()))) {
            return found(jar.stream().map(ZipEntry::getName)
                    .filter(name -> name.startsWith(folder) || name.startsWith(services))
                    .filter(name -> !name.endsWith("/") && !name.endsWith(".class")).collect(Collectors.toSet()));
        } catch (Throwable problem) {
            log.warn("finds nothing in its own jar", problem);
            return null;
        }
    }

    private static Map.Entry<Set<String>, Supplier<Function<String, Optional<URL>>>> found(Set<String> names) {
        ClassLoader ours = ModLauncherEntry.class.getClassLoader();
        return new SimpleImmutableEntry<>(names, () -> file -> Optional.ofNullable(ours.getResource(file)));
    }
}
