package net.neoforged.neoforgespi.locating;

import java.util.Optional;
import net.neoforged.fml.jarcontents.JarContents;

public interface IDiscoveryPipeline {
    /** Until 1.21.8. */
    Optional<IModFile> addJarContent(
            cpw.mods.jarhandling.JarContents contents, ModFileDiscoveryAttributes attributes, IncompatibleFileReporting reporting);

    Optional<IModFile> addJarContent(
            JarContents contents, ModFileDiscoveryAttributes attributes, IncompatibleFileReporting reporting);
}
