package gg.moru.mangchi.modlauncher;

import gg.moru.mangchi.core.About;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraftforge.forgespi.locating.IModFile;
import net.minecraftforge.forgespi.locating.IModLocator;

/** Has Forge find our {@link Listing}, and read it the way it reads what lies in {@code mods}. */
public final class ForgeListing implements IModLocator {
    private static final String OF_MODS = "net.minecraftforge.fml.loading.moddiscovery.ModsFolderLocator";

    @Override
    public List<?> scanMods() {
        try {
            Object reader = Class.forName(OF_MODS).getConstructor().newInstance();
            List<Object> found = new ArrayList<>();
            for (Object folder : Listing.of("forge", "mods.toml").toArray()) {
                Object mod = read(reader, (Path) folder);
                // Until 1.18.2 it may be none, and since then it has the reason in it.
                found.add(mod instanceof Optional ? ((Optional<?>) mod).get() : mod);
            }
            return found;
        } catch (Throwable problem) {
            Listing.isLost(problem);
            return Collections.emptyList();
        }
    }

    /** By a method that takes one path, and in older ones as many as one likes. */
    private static Object read(Object reader, Path folder) throws ReflectiveOperationException {
        for (Class<?> type = reader.getClass(); type != null; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                Class<?>[] parameters = method.getParameterTypes();
                boolean takesOne = parameters.length == 1 && parameters[0] == Path.class;
                if (method.getName().equals("createMod") && (takesOne || parameters.length == 1 && parameters[0] == Path[].class)) {
                    method.setAccessible(true);
                    return method.invoke(reader, takesOne ? folder : (Object) new Path[] {folder});
                }
            }
        }
        throw new NoSuchMethodException(OF_MODS + ".createMod");
    }

    @Override
    public String name() {
        return About.ID;
    }

    /** Forge's own does this for what it has read. */
    @Override
    public void scanFile(IModFile file, Consumer<Path> each) {}

    @Override
    public boolean isValid(IModFile file) {
        return true;
    }

    @Override
    public void initArguments(Map<String, ?> arguments) {}
}
