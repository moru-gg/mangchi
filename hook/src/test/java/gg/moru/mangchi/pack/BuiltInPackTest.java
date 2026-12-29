package gg.moru.mangchi.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.moru.mangchi.core.About;
import gg.moru.mangchi.core.Supply;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** With stand-ins for the game's types that have the same shapes, under names no game has. */
class BuiltInPackTest {
    enum Type { CLIENT_RESOURCES, SERVER_DATA }

    public interface Opens<T> {
        T it() throws IOException;
    }

    public interface Output extends BiConsumer<Place, Opens<InputStream>> {}

    /** A place as 1.20.1 makes it, and as 1.21.1 does. */
    public static class Place {
        final String name;

        Place(String name) {
            this.name = name;
        }

        public static Place of(String namespace, String path) {
            return new Place(namespace + ":" + path);
        }

        @Override
        public String toString() {
            return name;
        }
    }

    public interface OldPack extends AutoCloseable {
        Opens<InputStream> a(String... path);

        Opens<InputStream> b(Type type, Place place);

        void c(Type type, String namespace, String folder, Output output);

        Set<String> d(Type type);

        <T> T e(Object section) throws IOException;

        String f();

        default boolean g() {
            return true;
        }

        @Override
        void close();
    }

    /** Until 1.19.2, with how 1.18.2 is asked for a folder and how 1.19.2 is. */
    public interface OldestPack extends AutoCloseable {
        InputStream a(String path) throws IOException;

        InputStream b(Type type, Place place) throws IOException;

        Collection<Place> c(Type type, String namespace, String folder, int depth, Predicate<String> wanted);

        Collection<Place> c(Type type, String namespace, String folder, Predicate<Place> wanted);

        boolean h(Type type, Place place);

        Set<String> d(Type type);

        <T> T e(Object section) throws IOException;

        String f();

        @Override
        void close();
    }

    public static final class About1211 {
        private final String id;
        private final StringBuilder title;
        private final Optional<Object> known;

        public About1211(String id, StringBuilder title, Optional<Object> known) {
            this.id = id;
            this.title = title;
            this.known = known;
        }

        public String id() {
            return id;
        }

        public StringBuilder title() {
            return title;
        }

        public Optional<Object> known() {
            return known;
        }
    }

    public interface NewPack extends AutoCloseable {
        Opens<InputStream> a(String... path);

        Opens<InputStream> b(Type type, Place place);

        void c(Type type, String namespace, String folder, Output output);

        Set<String> d(Type type);

        <T> T e(Object section) throws IOException;

        About1211 about();

        default String f() {
            return about().id();
        }

        default Optional<Object> known() {
            return about().known();
        }

        @Override
        void close();
    }

    static class Old implements OldPack {
        private final String id;
        private final String namespace;

        Old(String id) {
            this(id, "theirs");
        }

        Old(String id, String namespace) {
            this.id = id;
            this.namespace = namespace;
        }

        public Opens<InputStream> a(String... path) {
            return null;
        }

        public Opens<InputStream> b(Type type, Place place) {
            return null;
        }

        public void c(Type type, String namespace, String folder, Output output) {}

        public Set<String> d(Type type) {
            return Collections.singleton(namespace);
        }

        public <T> T e(Object section) {
            return null;
        }

        public String f() {
            return id;
        }

        public void close() {}
    }

    static final class Oldest implements OldestPack {
        private final File file;

        Oldest(String file) {
            this.file = new File(file);
        }

        public InputStream a(String path) {
            return null;
        }

        public InputStream b(Type type, Place place) {
            return null;
        }

        public Collection<Place> c(Type type, String namespace, String folder, int depth, Predicate<String> wanted) {
            return null;
        }

        public Collection<Place> c(Type type, String namespace, String folder, Predicate<Place> wanted) {
            return null;
        }

        public boolean h(Type type, Place place) {
            return false;
        }

        public Set<String> d(Type type) {
            return Collections.singleton("theirs");
        }

        public <T> T e(Object section) {
            return null;
        }

        public String f() {
            return file.getName();
        }

        public void close() {}
    }

    static final class New implements NewPack {
        private final About1211 about;

        New(String id) {
            about = new About1211(id, new StringBuilder("title"), Optional.of("known"));
        }

        public Opens<InputStream> a(String... path) {
            return null;
        }

        public Opens<InputStream> b(Type type, Place place) {
            return null;
        }

        public void c(Type type, String namespace, String folder, Output output) {}

        public Set<String> d(Type type) {
            return Collections.singleton("theirs");
        }

        public <T> T e(Object section) {
            return null;
        }

        public About1211 about() {
            return about;
        }

        public void close() {}
    }

    @TempDir
    Path game;

    private OneMod mod;

    @AfterEach
    void close() throws InterruptedException {
        mod.close();
    }

    private Supply translations() throws Exception {
        mod = new OneMod(game, "1.20.1", "create", "assets/create/lang/en_us.json", "{\"shaft\":\"Shaft\"}", "shaft", "축");
        return mod.translations;
    }

    private static String read(Opens<InputStream> file) throws IOException {
        try (InputStream in = file.it()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            for (int b = in.read(); b >= 0; b = in.read()) {
                out.write(b);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void standsAmongThePacksOfEitherVersion() throws Exception {
        List<Object> old = new ArrayList<>(Arrays.asList(
                new Old("vanilla"), new Old("mod_resources"), new Old("file/mine.zip"), new Old("server")));
        List<Object> fresh = Arrays.asList(new New("vanilla"), new New("server/00/a"));
        BuiltInPack.from(translations());

        List<Object> among = BuiltInPack.among(old);
        assertEquals(4, old.size());
        assertEquals(
                Arrays.asList("vanilla", "mod_resources", About.ID, "file/mine.zip", "server"),
                among.stream().map(pack -> ((OldPack) pack).f()).collect(Collectors.toList()));
        OldPack ours = (OldPack) among.get(2);
        assertEquals("{\"shaft\":\"축\"}", read(ours.b(Type.CLIENT_RESOURCES, new Place("create:lang/ko_kr.json"))));
        assertNull(ours.b(Type.CLIENT_RESOURCES, new Place("create:lang/ja_jp.json")));
        assertNull(ours.b(Type.SERVER_DATA, new Place("create:lang/ko_kr.json")));
        assertNotNull(ours.a("pack.mcmeta"));
        assertNull(ours.e("anything"));
        assertEquals(true, ours.g());
        assertEquals(ours, ours);
        assertFalse(ours.equals(among.get(0)));
        assertFalse(ours.toString().isEmpty());
        ours.close();
        List<String> listed = new ArrayList<>();
        ours.c(Type.CLIENT_RESOURCES, "create", "lang", (place, file) -> {
            try {
                listed.add(place + " " + read(file));
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        });
        assertEquals(Collections.singletonList("create:lang/ko_kr.json {\"shaft\":\"축\"}"), listed);
        // Also for mods that get a translation only later, and for what is in none of these packs.
        assertEquals(new HashSet<>(Arrays.asList("theirs", "create", About.ID, About.ID + "-off")), ours.d(Type.CLIENT_RESOURCES));
        assertEquals(Collections.emptySet(), ours.d(Type.SERVER_DATA));

        NewPack newer = (NewPack) BuiltInPack.among(fresh).get(1);
        assertEquals(About.ID, newer.f());
        assertEquals(About.ID, newer.about().id());
        assertSame(((NewPack) fresh.get(0)).about().title(), newer.about().title());
        assertEquals(Optional.empty(), newer.known());
    }

    /** So the game has them when a modpack's options name a pack of its own, and none of the loader's. */
    @Test
    void standsAboveTheModsWhereTheyAreOverAPersonsPack() throws Exception {
        List<Object> packs = Arrays.asList(
                new Old("vanilla"), new Old("file/of the modpack"), new Old("fabric", "later"), new Old("file/mine.zip", "mine"));
        BuiltInPack.from(translations());

        List<Object> among = BuiltInPack.among(packs);
        assertEquals(
                Arrays.asList("vanilla", "file/of the modpack", "fabric", About.ID, "file/mine.zip"),
                among.stream().map(pack -> ((OldPack) pack).f()).collect(Collectors.toList()));
        // The first translation of any of them may come while the game runs.
        assertEquals(new HashSet<>(Arrays.asList("theirs", "later", "mine", "create", About.ID, About.ID + "-off")), ((OldPack) among.get(3)).d(Type.CLIENT_RESOURCES));
    }

    /** They only have the name of their file then, and a mod may load some of its own from another folder. */
    @Test
    void staysBelowWhatAPersonHasChosenUntil1192() throws Exception {
        BuiltInPack.from(translations());
        for (String chosen : new String[] {"resourcepacks/mine.zip", "/game/server-resource-packs/0a1b", "saves/World/resources.zip"}) {
            List<Object> packs = Arrays.asList(new Oldest("vanilla"), new Oldest("config/openloader/resources/pack.zip"), new Oldest(chosen));
            assertEquals(
                    Arrays.asList("vanilla", "pack.zip", About.ID, new File(chosen).getName()),
                    BuiltInPack.among(packs).stream().map(pack -> ((OldestPack) pack).f()).collect(Collectors.toList()));
        }
    }

    @Test
    void opensItsFilesItselfUntil1192() throws Exception {
        BuiltInPack.from(translations());
        OldestPack ours = (OldestPack) BuiltInPack.among(Collections.singletonList(new Oldest("vanilla"))).get(1);
        assertEquals(About.ID, ours.f());
        Place korean = new Place("create:lang/ko_kr.json");
        assertTrue(ours.h(Type.CLIENT_RESOURCES, korean));
        assertFalse(ours.h(Type.SERVER_DATA, korean));
        assertFalse(ours.h(Type.CLIENT_RESOURCES, new Place("create:lang/ja_jp.json")));
        assertEquals("{\"shaft\":\"축\"}", read(() -> ours.b(Type.CLIENT_RESOURCES, korean)));
        assertThrows(IOException.class, () -> ours.b(Type.CLIENT_RESOURCES, new Place("create:lang/ja_jp.json")));
        assertFalse(read(() -> ours.a("pack.mcmeta")).isEmpty());
        assertEquals("[create:lang/ko_kr.json]", ours.c(Type.CLIENT_RESOURCES, "create", "lang", 9, "ko_kr.json"::equals).toString());
        assertEquals("[create:lang/ko_kr.json]",
                ours.c(Type.CLIENT_RESOURCES, "create", "lang", place -> place.name.endsWith("lang/ko_kr.json")).toString());
        assertEquals("[]", ours.c(Type.SERVER_DATA, "create", "lang", place -> true).toString());
        assertTrue(ours.d(Type.CLIENT_RESOURCES).contains("theirs"));
    }
}
