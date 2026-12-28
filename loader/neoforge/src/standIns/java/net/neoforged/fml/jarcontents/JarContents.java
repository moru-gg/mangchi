package net.neoforged.fml.jarcontents;

import java.io.IOException;
import java.nio.file.Path;

public interface JarContents {
    static JarContents ofPath(Path path) throws IOException {
        throw new UnsupportedOperationException();
    }

    byte[] readFile(String path) throws IOException;
}
