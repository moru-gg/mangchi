package gg.moru.mangchi.modlauncher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.core.Log;
import java.lang.reflect.Method;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

class LastPluginTest {
    private final List<String> loaded = new ArrayList<>();
    private final ClassLoader before = Thread.currentThread().getContextClassLoader();
    private final LastPlugin plugin = new LastPlugin(Paths.get("."), new Log() {
        @Override
        public void info(String message) {}

        @Override
        public void warn(String message, Throwable cause) {}
    });

    @BeforeEach
    void theGameHasItsClassLoader() {
        Thread.currentThread().setContextClassLoader(new ClassLoader(null) {
            @Override
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                loaded.add(name);
                throw new ClassNotFoundException(name);
            }
        });
    }

    @AfterEach
    void andNobodyElseGetsIt() {
        Thread.currentThread().setContextClassLoader(before);
    }

    private void asked(String type, String reason) {
        plugin.handlesClass(Type.getObjectType(type), false, reason);
    }

    /** Any earlier, and mods would share their libraries with the game: GeckoLib and RandomPatches end it then. */
    @Test
    void untilTheGamesFirstClassNothingComesThroughItsClassLoader() throws ReflectiveOperationException {
        for (Method method : LastPlugin.class.getMethods()) {
            if (method.getName().equals("initializeLaunch")) {
                method.setAccessible(true);
                method.invoke(plugin, new Object[method.getParameterCount()]);
            }
        }
        asked("some/mod/MixinPlugin", "classloading");
        asked("net/minecraft/client/main/Main", "mixin");
        assertEquals(Collections.emptyList(), loaded);
        asked("net/minecraft/client/main/Main", "classloading");
        asked("net/minecraft/client/Minecraft", "classloading");
        assertEquals(Collections.singletonList(Inside.class.getName()), loaded);
    }
}
