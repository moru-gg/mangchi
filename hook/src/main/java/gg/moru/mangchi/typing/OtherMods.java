package gg.moru.mangchi.typing;

import gg.moru.mangchi.core.Loader;

/** Mods that deal with input methods themselves. Whoever has one of them has chosen it for typing. */
final class OtherMods {
    private static final String[] IDS = {
        "caramelchat", "koreanpatch", "koreanify", "hangul", "koreanchat", "bkc", "cocoainput", "neococoa", "imblocker",
        "ingameime", "contingameimesuper", "doumi", "inlineime", "tnze-s-ime-mod", "jime", "chineseime",
    };

    private OtherMods() {}

    /** The first of them that is there; null for none. Asked once every mod is known. */
    static String find(Loader loader, ClassLoader game) throws ReflectiveOperationException {
        for (String id : IDS) {
            if (isThere(loader, game, id)) {
                return id;
            }
        }
        return null;
    }

    private static boolean isThere(Loader loader, ClassLoader game, String id) throws ReflectiveOperationException {
        if (loader == Loader.FABRIC || loader == Loader.QUILT) {
            Class<?> fabric = Class.forName("net.fabricmc.loader.api.FabricLoader", true, game);
            return (boolean) fabric.getMethod("isModLoaded", String.class).invoke(fabric.getMethod("getInstance").invoke(null), id);
        }
        Class<?> list;
        try {
            list = Class.forName(loader == Loader.NEOFORGE ? "net.neoforged.fml.ModList" : "net.minecraftforge.fml.ModList", true, game);
        } catch (ClassNotFoundException older) {
            Class<?> forge = Class.forName("net.minecraftforge.fml.common.Loader", true, game);
            return (boolean) forge.getMethod("isModLoaded", String.class).invoke(null, id);
        }
        return (boolean) list.getMethod("isLoaded", String.class).invoke(list.getMethod("get").invoke(null), id);
    }
}
