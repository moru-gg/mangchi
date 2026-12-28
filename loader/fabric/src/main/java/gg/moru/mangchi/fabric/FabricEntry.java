package gg.moru.mangchi.fabric;

import gg.moru.mangchi.Start;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.GameLog;
import gg.moru.mangchi.hook.Rewriting;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/** Fabric's and Quilt's way in: before the game's own {@code main}. */
public final class FabricEntry implements PreLaunchEntrypoint {
    @Override
    public void onPreLaunch() {
        Log log = new GameLog();
        try {
            FabricLoader loader = FabricLoader.getInstance();
            ModContainer minecraft = loader.getModContainer("minecraft").get();
            Game game = new Game(
                    loader.isModLoaded("quilt_loader") ? Loader.QUILT : Loader.FABRIC,
                    minecraft.getMetadata().getVersion().getFriendlyString(),
                    loader.getGameDir(),
                    log);
            Knot.show(new Rewriting(Start.with(game), new KnotOrigins(loader), log));
        } catch (Throwable problem) {
            log.warn("stays out of this start", problem);
        }
    }
}
