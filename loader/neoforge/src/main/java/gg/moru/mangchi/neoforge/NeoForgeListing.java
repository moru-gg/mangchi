package gg.moru.mangchi.neoforge;

import gg.moru.mangchi.hook.GameLog;
import java.net.URI;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.Collections;
import net.neoforged.fml.jarcontents.JarContents;
import net.neoforged.neoforgespi.ILaunchContext;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFileCandidateLocator;
import net.neoforged.neoforgespi.locating.IncompatibleFileReporting;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;

/** What NeoForge shows of us in its list of mods: a folder in our jar, as Forge and older NeoForges get one. */
public final class NeoForgeListing implements IModFileCandidateLocator {
    private static final String FOLDER = "/META-INF/neoforge26/mangchi.jar";

    @Override
    public void findCandidates(ILaunchContext context, IDiscoveryPipeline mods) {
        if (startsWithModLauncher()) {
            // The other one of us does it there.
            return;
        }
        try {
            if (context.getRequiredDistribution().isClient()) {
                mods.addJarContent(
                        JarContents.ofPath(folder()), ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.IGNORE);
            }
        } catch (Throwable problem) {
            new GameLog().warn("not in the list of mods", problem);
        }
    }

    private static boolean startsWithModLauncher() {
        try {
            Class.forName("cpw.mods.modlauncher.Launcher", false, NeoForgeListing.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException gone) {
            return false;
        }
    }

    /** Stays open: NeoForge reads our name and our picture there whenever somebody looks at the list. */
    private static Path folder() throws Exception {
        URI address = NeoForgeListing.class.getResource(FOLDER + "/META-INF/neoforge.mods.toml").toURI();
        return FileSystems.newFileSystem(address, Collections.<String, Object>emptyMap()).getPath(FOLDER);
    }
}
