package gg.moru.mangchi.screen;

import gg.moru.mangchi.core.About;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.hook.Names;
import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/** Our line in the list of mods that Forge and NeoForge have: its button opens our screens. */
final class ModsList {
    private ModsList() {}

    /** @param door makes a screen of the game out of the one it is opened from */
    static void addButton(Game game, ClassLoader loader, UnaryOperator<Object> door) throws ReflectiveOperationException {
        boolean isNeoForge = game.getLoader() == Loader.NEOFORGE;
        if (!isNeoForge && game.getLoader() != Loader.FORGE) {
            return;
        }
        Class<?> list;
        try {
            list = Class.forName(isNeoForge ? "net.neoforged.fml.ModList" : "net.minecraftforge.fml.ModList", true, loader);
        } catch (ClassNotFoundException older) {
            // There our line itself says what its button opens.
            return;
        }
        Object mods = list.getMethod("get").invoke(null);
        Optional<?> us = (Optional<?>) list.getMethod("getModContainerById", String.class).invoke(mods, About.ID);
        if (!us.isPresent()) {
            return;
        }
        BiFunction<Object, Object, Object> open = (container, before) -> door.apply(before);
        if (isNeoForge) {
            Class<?> factory = Class.forName("net.neoforged.neoforge.client.gui.IConfigScreenFactory", true, loader);
            extend(us.get(), factory, Proxy.newProxyInstance(factory.getClassLoader(), new Class<?>[] {factory}, (proxy, method, args) ->
                    method.getName().equals("createScreen") ? open.apply(args[0], args[1]) : method.invoke(open, args)));
            return;
        }
        Class<?> factory = Class.forName(Names.get("forge-button").replace('/', '.'), true, loader);
        extend(us.get(), factory, factory.getConstructor(BiFunction.class).newInstance(open));
    }

    private static void extend(Object mod, Class<?> point, Object extension) throws ReflectiveOperationException {
        mod.getClass().getMethod("registerExtensionPoint", Class.class, Supplier.class).invoke(mod, point, (Supplier<Object>) () -> extension);
    }
}
