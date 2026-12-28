package net.neoforged.fml.loading;

import java.nio.file.Path;
import net.neoforged.api.distmarker.Dist;

public final class FMLLoader {
    private FMLLoader() {}

    public static FMLLoader getCurrent() {
        throw new UnsupportedOperationException();
    }

    public Dist getDist() {
        throw new UnsupportedOperationException();
    }

    public Path getGameDir() {
        throw new UnsupportedOperationException();
    }

    public VersionInfo getVersionInfo() {
        throw new UnsupportedOperationException();
    }

    public LoadingModList getLoadingModList() {
        throw new UnsupportedOperationException();
    }
}
