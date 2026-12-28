package gg.moru.mangchi.modlauncher;

import cpw.mods.jarhandling.JarContents;
import net.neoforged.neoforgespi.ILaunchContext;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFileCandidateLocator;
import net.neoforged.neoforgespi.locating.IncompatibleFileReporting;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;

/** Has NeoForge find our {@link Listing}. */
public final class NeoForgeListing implements IModFileCandidateLocator {
    @Override
    public void findCandidates(ILaunchContext context, IDiscoveryPipeline mods) {
        try {
            Class.forName("cpw.mods.modlauncher.Launcher", false, NeoForgeListing.class.getClassLoader());
        } catch (ClassNotFoundException gone) {
            // From 26.1 on, where loader/neoforge does this.
            return;
        }
        try {
            // By its path it would be our jar to NeoForge, which it has already seen.
            Listing.of("neoforge", "neoforge.mods.toml").forEach(folder -> mods.addJarContent(
                    JarContents.of(folder), ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.IGNORE));
        } catch (Throwable problem) {
            Listing.isLost(problem);
        }
    }
}
