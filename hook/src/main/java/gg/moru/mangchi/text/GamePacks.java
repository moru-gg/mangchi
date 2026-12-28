package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Packs;
import gg.moru.mangchi.hook.Names;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** The packs of the game. What their methods are called is another word in each version, but not what they take and give. */
final class GamePacks implements Packs {
    private final Object packs;
    /** Gives all files at a place, in a list. */
    private Method files;
    private final Constructor<?> place;
    private Set<String> names = Collections.emptySet();

    @SuppressWarnings("unchecked")
    GamePacks(Object packs) throws ReflectiveOperationException {
        this.packs = packs;
        for (Method method : Names.type("resources", packs).getMethods()) {
            if (method.getReturnType() == Set.class && method.getParameterCount() == 0) {
                names = (Set<String>) method.invoke(packs);
            } else if (method.getReturnType() == List.class && method.getParameterCount() == 1) {
                files = method;
            }
        }
        place = files.getParameterTypes()[0].getDeclaredConstructor(String.class, String.class);
        place.setAccessible(true);
    }

    @Override
    public Set<String> getNames() {
        return names;
    }

    @Override
    public List<InputStream> files(String name, String path) {
        List<InputStream> open = new ArrayList<>();
        try {
            for (Object file : (List<?>) files.invoke(packs, place.newInstance(name, path))) {
                for (Method method : file.getClass().getMethods()) {
                    if (method.getReturnType() == InputStream.class && method.getParameterCount() == 0) {
                        method.setAccessible(true);
                        open.add((InputStream) method.invoke(file));
                        break;
                    }
                }
            }
        } catch (InvocationTargetException none) {
            // So the game says until 1.18 that there is no such file.
        } catch (ReflectiveOperationException changed) {
            throw new IllegalStateException(changed);
        }
        return open;
    }
}
