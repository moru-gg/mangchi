package gg.moru.mangchi.fabric;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class KnotOriginsTest {
    @TempDir
    Path folder;

    /** The loader has a jar as the root of a file system, Java's class loader has it as an address. */
    @Test
    void knowsAJarByBothItsAddresses() throws Exception {
        for (String name : new String[] {"a.jar", "[1.20.1] a+b.jar", "한글 모드.jar", "100% é#1;.jar", "{x}^`.jar"}) {
            Path jar = folder.resolve(name);
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
                zip.putNextEntry(new ZipEntry("a/B.class"));
                zip.write("x".getBytes(StandardCharsets.UTF_8));
            }
            URI uri = URI.create("jar:" + jar.toUri());
            try (FileSystem system = FileSystems.newFileSystem(uri, Collections.<String, Object>emptyMap());
                    URLClassLoader loader = new URLClassLoader(new URL[] {jar.toUri().toURL()}, null)) {
                String root = system.getPath("/").toUri().toString();
                String type = loader.getResource("a/B.class").toString();
                assertEquals(
                        KnotOrigins.plain(root),
                        KnotOrigins.plain(type.substring(0, type.length() - "a/B.class".length())),
                        name);
            }
        }
    }
}
