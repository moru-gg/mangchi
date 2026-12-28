package gg.moru.mangchi.modlauncher;

import cpw.mods.modlauncher.Launcher;
import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import gg.moru.mangchi.core.About;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Rewriting;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

/**
 * Sees each class after Mixin, which is a launch plugin too. ModLauncher takes plugins from the loader's own
 * jars alone and keeps them in a map without an order; a transformer, which a jar in {@code mods} may bring,
 * has its turn before Mixin, where another mod's mixin would no longer find what it wants to change. So the
 * map is exchanged for one with this plugin at its end.
 */
final class LastPlugin implements ILaunchPluginService {
    /** Sees each class, and says whether it changed it; null while nobody has started. */
    private volatile Predicate<ClassNode> rewriting;
    /** The game's; null when everything has been started. */
    private volatile Path folder;
    private final Log log;

    LastPlugin(Predicate<ClassNode> rewriting) {
        this.rewriting = rewriting;
        log = null;
    }

    /** For a game whose class loader has to be there first, which is until 1.16.5. */
    LastPlugin(Path folder, Log log) {
        this.folder = folder;
        this.log = log;
    }

    static void show(LastPlugin last) throws ReflectiveOperationException {
        Unlocked unlocked = new Unlocked();
        Object plugins = unlocked.get(Launcher.INSTANCE, "launchPlugins");
        Map<String, ILaunchPluginService> ordered = new LinkedHashMap<>();
        for (Object plugin : ((Map<?, ?>) unlocked.get(plugins, "plugins")).values()) {
            ordered.put(((ILaunchPluginService) plugin).name(), (ILaunchPluginService) plugin);
        }
        ordered.put(last.name(), last);
        unlocked.set(plugins, "plugins", ordered);
    }

    /**
     * With the first class of the game. ModLauncher tells its plugins of the start before that, but by then Forge has not
     * said yet which libraries the game's class loader has to leave alone. The first class it loads also starts all of
     * the mods' mixin plugins, and those would get a library out of a mod that carries one, and the game later another.
     */
    @SuppressWarnings("unchecked")
    private void start() {
        Path folder = this.folder;
        this.folder = null;
        try {
            ClassLoader game = Thread.currentThread().getContextClassLoader();
            rewriting = (Predicate<ClassNode>) Class.forName(Inside.class.getName(), true, game)
                    .getMethod("start", Path.class).invoke(null, folder);
        } catch (Throwable problem) {
            log.warn("stays out of this start", problem);
        }
    }

    @Override
    public String name() {
        return About.ID;
    }

    @Override
    public EnumSet<Phase> handlesClass(Type type, boolean isEmpty) {
        return EnumSet.noneOf(Phase.class);
    }

    /** Mixin and the frame computer ask for classes too; only the game's asking defines them. */
    @Override
    public EnumSet<Phase> handlesClass(Type type, boolean isEmpty, String reason) {
        String name = type.getInternalName();
        if (isEmpty || !reason.equals("classloading") || Rewriting.isOwn(name)) {
            return EnumSet.noneOf(Phase.class);
        }
        if (folder != null && name.startsWith("net/minecraft/")) {
            start();
        }
        return rewriting == null ? EnumSet.noneOf(Phase.class) : EnumSet.of(Phase.AFTER);
    }

    @Override
    public int processClassWithFlags(Phase phase, ClassNode node, Type type, String reason) {
        return rewriting.test(node) ? ComputeFlags.SIMPLE_REWRITE : ComputeFlags.NO_REWRITE;
    }

    /**
     * ModLauncher is a Java module that opens its private fields to nobody. {@code sun.misc.Unsafe} is the one
     * way past that without a word on the command line.
     */
    private static final class Unlocked {
        private final Class<?> type = Class.forName("sun.misc.Unsafe");
        private final Object unsafe;

        Unlocked() throws ReflectiveOperationException {
            Field instance = type.getDeclaredField("theUnsafe");
            instance.setAccessible(true);
            unsafe = instance.get(null);
        }

        Object get(Object of, String field) throws ReflectiveOperationException {
            return type.getMethod("getObject", Object.class, long.class).invoke(unsafe, of, place(of, field));
        }

        void set(Object of, String field, Object value) throws ReflectiveOperationException {
            type.getMethod("putObjectVolatile", Object.class, long.class, Object.class)
                    .invoke(unsafe, of, place(of, field), value);
        }

        private long place(Object of, String field) throws ReflectiveOperationException {
            return (Long) type.getMethod("objectFieldOffset", Field.class)
                    .invoke(unsafe, of.getClass().getDeclaredField(field));
        }
    }
}
