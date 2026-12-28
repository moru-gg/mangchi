package gg.moru.mangchi.neoforge;

import gg.moru.mangchi.Start;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.GameLog;
import gg.moru.mangchi.hook.LoaderJar;
import gg.moru.mangchi.hook.Rewriting;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforgespi.transformation.ClassProcessorProvider;

/**
 * The way into NeoForge from 26.1 on, which starts without ModLauncher and asks for this when all mods are found and
 * before any of their classes is loaded. It looks for it only in jars that also bring something to find mods with,
 * and those are no mods to it: {@link NeoForgeListing} is why we are asked at all.
 */
public final class NeoForgeEntry implements ClassProcessorProvider {
    @Override
    public void createProcessors(Context context, Collector processors) {
        Log log = new GameLog();
        try {
            FMLLoader loader = FMLLoader.getCurrent();
            if (loader.getDist().isClient()) {
                Game game = new Game(Loader.NEOFORGE, loader.getVersionInfo().mcVersion(), loader.getGameDir(), log);
                game.setLoaderJar(LoaderJar.find("net/neoforged/neoforge", loader.getVersionInfo().neoForgeVersion()));
                ModPackages mods = new ModPackages(loader.getLoadingModList());
                processors.add(new LastProcessor(new Rewriting(Start.with(game), mods, log), mods));
            }
        } catch (Throwable problem) {
            log.warn("stays out of this start", problem);
        }
    }
}
