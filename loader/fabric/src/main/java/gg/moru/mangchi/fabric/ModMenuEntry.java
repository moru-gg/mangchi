package gg.moru.mangchi.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import gg.moru.mangchi.screen.Entrance;
import java.lang.reflect.Proxy;

/** Our line in Mod Menu: its button opens our screens. Loaded by nobody but Mod Menu. */
public final class ModMenuEntry implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        Class<?> factory = ConfigScreenFactory.class;
        // It makes a screen of a screen, and what the game calls those depends on its version.
        return (ConfigScreenFactory<?>) Proxy.newProxyInstance(factory.getClassLoader(), new Class<?>[] {factory},
                (proxy, method, args) -> method.getDeclaringClass() == Object.class ? method.invoke(this, args) : Entrance.door(args[0]));
    }
}
