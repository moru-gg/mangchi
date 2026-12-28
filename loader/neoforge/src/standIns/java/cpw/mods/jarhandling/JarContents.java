package cpw.mods.jarhandling;

import java.nio.file.Path;

public interface JarContents {
    static JarContents of(Path path) {
        throw new UnsupportedOperationException();
    }
}
