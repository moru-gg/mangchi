package gg.moru.mangchi.launchwrapper;

import gg.moru.mangchi.Start;
import gg.moru.mangchi.core.About;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.GameLog;
import gg.moru.mangchi.hook.Rewriting;
import java.io.File;
import java.util.Map;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraftforge.fml.relauncher.FMLLaunchHandler;
import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

/**
 * The way into Forge for 1.12.2, which starts through LaunchWrapper. The jar's manifest names this class, a word that
 * no other loader looks for, and Forge leaves the rest of the jar alone then.
 */
@IFMLLoadingPlugin.Name(About.ID)
@IFMLLoadingPlugin.MCVersion(LaunchWrapperEntry.GAME)
@IFMLLoadingPlugin.TransformerExclusions(About.PACKAGE + ".")
public final class LaunchWrapperEntry implements IFMLLoadingPlugin {
    static final String GAME = "1.12.2";

    /** Null as long as we have nothing to do with this start. */
    static volatile LaunchOrigins origins;

    private final Log log = new GameLog();

    /** Called when all of these are found, and before any class of the game is loaded. */
    @Override
    public void injectData(Map<String, Object> data) {
        if (!FMLLaunchHandler.side().isClient()) {
            return;
        }
        try {
            LaunchClassLoader loader = (LaunchClassLoader) getClass().getClassLoader();
            Game game = new Game(Loader.FORGE, GAME, ((File) data.get("mcLocation")).toPath(), log);
            LaunchOrigins origins = new LaunchOrigins(loader);
            LastTransformer.show(new Rewriting(Start.with(game), origins, log), loader);
            LaunchWrapperEntry.origins = origins;
        } catch (Throwable problem) {
            log.warn("stays out of this start", problem);
        }
    }

    /** By its name: Forge's own classes don't have the game's names in them yet. */
    @Override
    public String getModContainerClass() {
        return About.PACKAGE + ".launchwrapper.Listing";
    }

    /** One given here would be asked before Mixin. */
    @Override
    public String[] getASMTransformerClass() {
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }
}
