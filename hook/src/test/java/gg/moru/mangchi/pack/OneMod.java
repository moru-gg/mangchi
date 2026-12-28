package gg.moru.mangchi.pack;

import com.sun.net.httpserver.HttpServer;
import gg.moru.mangchi.core.About;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.core.Supply;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** A game with one mod that has one file, and a site with its translation. */
public final class OneMod {
    private static final Log QUIET = new Log() {
        @Override
        public void info(String message) {}

        @Override
        public void warn(String message, Throwable cause) {
            throw new AssertionError(message, cause);
        }
    };

    public final Supply translations;
    private final HttpServer site;

    public OneMod(Path game, String version, String id, String path, String text, String key, String korean) throws Exception {
        Files.createDirectories(game.resolve("mods"));
        try (ZipOutputStream jar = new ZipOutputStream(Files.newOutputStream(game.resolve("mods/" + id + ".jar")))) {
            jar.putNextEntry(new ZipEntry(path));
            jar.write(text.getBytes(StandardCharsets.UTF_8));
        }
        byte[] file = gzip("{\"lang\":{\"" + key + "\":[[\"" + korean + "\"]]}}");
        StringBuilder hash = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(file)) {
            hash.append(String.format("%02x", b));
        }
        byte[] index = gzip("{\"format\":1,\"files\":{\"" + id + "\":[\"" + hash + "\"," + file.length + ",[]]}}");
        site = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        site.createContext("/", exchange -> {
            byte[] body = exchange.getRequestURI().getPath().startsWith("/files/") ? file : index;
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        site.start();
        translations = new Supply(
                new Game(Loader.FORGE, version, game, QUIET),
                "http://127.0.0.1:" + site.getAddress().getPort() + "/", 10_000);
        translations.remember("ko_kr");
    }

    private static byte[] gzip(String text) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return bytes.toByteArray();
    }

    public void close() throws InterruptedException {
        site.stop(0);
        // They work until the game ends, and write into the folder that goes away now.
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread.getName().startsWith(About.ID)) {
                thread.interrupt();
                thread.join(10_000);
            }
        }
    }
}
