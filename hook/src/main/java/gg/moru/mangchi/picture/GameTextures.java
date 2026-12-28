package gg.moru.mangchi.picture;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.core.PictureKind;
import gg.moru.mangchi.core.Pictures;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.core.Textures;
import gg.moru.mangchi.hook.Locations;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.text.GameLanguage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Gives the game pictures in the player's language where one is loaded. One that it has loaded already is
 * changed for another between two frames: that one's file was read beside the game, and the first stays at
 * hand, for who wants to see the original.
 */
public final class GameTextures implements Textures {
    /** Which of the two this thread reads for us; nothing where the game reads for itself. */
    private static final ThreadLocal<Reading> READING = new ThreadLocal<>();
    private static volatile GameTextures on;

    private final Pictures pictures;
    private final Path folder;
    private final Log log;
    private final Loading loading = Loading.ofThisGame();
    private final Executor beside = Executors.newSingleThreadExecutor(work -> {
        Thread thread = new Thread(work, "mangchi textures");
        thread.setDaemon(true);
        return thread;
    });

    /** Null before the game has loaded its first picture. */
    private volatile Locations locations;
    /** The game's own way to all files; the same for as long as it runs. */
    private volatile Object files;
    private final Map<String, Place> byName = new ConcurrentHashMap<>();
    /** Those of FancyMenu, which loads its pictures itself, and one for each time it shows them. */
    private final Set<Place> ofMenus = ConcurrentHashMap.newKeySet();
    private volatile boolean isHeld;
    /** The game's textures by their names. Only on its thread, as the next. */
    private Map<Object, Object> textures;
    /** How often the game has read its packs. */
    private int turn;
    private boolean isBroken;

    /** Where the game has a picture in use. */
    private static final class Place {
        final String name;
        /** The menu's own object for it; null where the game knows it by its name. */
        final WeakReference<Object> menu;
        volatile boolean isOurs;

        // These only on the game's thread.

        /** The other one of the two, once somebody has wanted it: the original where ours is in use. */
        Object other;
        boolean isReadingOurs;
        boolean isReadingOriginal;
        /** While ours was being read, there came a newer one. */
        boolean isLate;

        Place(String name, Object menu) {
            this.name = name;
            this.menu = menu == null ? null : new WeakReference<>(menu);
        }

        boolean begin(boolean wantsOurs) {
            boolean isUnderWay = wantsOurs ? isReadingOurs : isReadingOriginal;
            set(wantsOurs, true);
            return !isUnderWay;
        }

        void set(boolean wantsOurs, boolean isUnderWay) {
            if (wantsOurs) {
                isReadingOurs = isUnderWay;
            } else {
                isReadingOriginal = isUnderWay;
            }
        }
    }

    private static final class Reading {
        final boolean wantsOurs;
        volatile boolean isOurs;

        Reading(boolean wantsOurs) {
            this.wantsOurs = wantsOurs;
        }

        /** What this thread reads meanwhile is this one. */
        <T> T during(Callable<T> work) {
            READING.set(this);
            try {
                return work.call();
            } catch (Exception problem) {
                throw new IllegalStateException(problem);
            } finally {
                READING.remove();
            }
        }
    }

    private GameTextures(Pictures pictures, Path folder, Log log) {
        this.pictures = pictures;
        this.folder = folder.toAbsolutePath().normalize();
        this.log = log;
    }

    static void start(Supply translations, Path folder) {
        Pictures pictures = translations.getPictures();
        GameTextures textures = new GameTextures(pictures, folder, translations.getLog());
        pictures.turn(translations.getPictureKinds());
        on = textures;
        pictures.start(textures, translations::await);
    }

    /** Whether somebody wants to see that one in his language now. */
    private boolean isWanted(String name) {
        return !isHeld && pictures.isOn(name);
    }

    // Called by the classes of the game and of mods, on any thread.

    /** The game is about to load a picture by its name. */
    public static InputStream open(InputStream file, Object location) throws IOException {
        GameTextures textures = on;
        return textures == null ? file : textures.ofGame(file, location);
    }

    private InputStream ofGame(InputStream file, Object location) throws IOException {
        if (locations == null) {
            locations = new Locations(location.getClass());
        }
        String name = location.toString();
        if (!pictures.has(name)) {
            Place place = byName.get(name);
            if (place != null) {
                place.isOurs = false;
            }
            return file;
        }
        Reading reading = READING.get();
        if (reading != null && !reading.wantsOurs) {
            return file;
        }
        byte[] original = read(file);
        byte[] ours = choose(name, original, reading != null || isWanted(name));
        if (reading == null) {
            byName.computeIfAbsent(name, unknown -> new Place(name, null)).isOurs = ours != null;
        } else {
            reading.isOurs = ours != null;
        }
        return new ByteArrayInputStream(ours == null ? original : ours);
    }

    /** A menu is about to load a picture. @param from a path, or a name as the game has them */
    public static InputStream openOfMenu(InputStream file, String from, Object texture) throws IOException {
        GameTextures textures = on;
        return textures == null ? file : textures.ofMenu(file, from, texture);
    }

    private InputStream ofMenu(InputStream file, String from, Object texture) throws IOException {
        String path = pictures.has(from) ? null : below(from);
        String name = path == null ? from : path;
        Place place = new Place(name, texture);
        InputStream chosen = file;
        if (pictures.has(name)) {
            byte[] original = read(file);
            byte[] ours = choose(name, original, isWanted(name));
            place.isOurs = ours != null;
            chosen = new ByteArrayInputStream(ours == null ? original : ours);
        }
        // Also one without a translation: that may come while the game runs, and nothing else knows where a menu has it.
        ofMenus.add(place);
        return chosen;
    }

    /**
     * A page of a guide is about to load a picture, which it does each time somebody opens it. The name it has for
     * that one leaves out the guide's folder.
     */
    public static byte[] ofGuide(byte[] original) {
        GameTextures textures = on;
        String name = textures == null ? null : textures.pictures.nameOf(original);
        if (name == null) {
            return original;
        }
        byte[] ours = textures.choose(name, original, textures.isWanted(name));
        return ours == null ? original : ours;
    }

    private byte[] choose(String name, byte[] original, boolean wantsOurs) {
        try {
            if (wantsOurs) {
                return pictures.instead(name, original);
            }
            pictures.leave(name);
            return null;
        } catch (RuntimeException | LinkageError problem) {
            log.warn("a picture stays as it is", problem);
            return null;
        }
    }

    /** The path below the game's folder in small letters, as recipes have it; null for one that leads elsewhere. */
    private String below(String path) {
        try {
            Path file = Paths.get(path).toAbsolutePath().normalize();
            return file.startsWith(folder)
                    ? folder.relativize(file).toString().replace('\\', '/').toLowerCase(Locale.ROOT) : null;
        } catch (InvalidPathException noPath) {
            return null;
        }
    }

    private static byte[] read(InputStream file) throws IOException {
        try (InputStream from = file) {
            ByteArrayOutputStream all = new ByteArrayOutputStream(Math.max(from.available(), 1024));
            byte[] buffer = new byte[16 * 1024];
            for (int count; (count = from.read(buffer)) >= 0; ) {
                all.write(buffer, 0, count);
            }
            return all.toByteArray();
        }
    }

    // Called by what draws the pictures, on its own thread.

    @Override
    public byte[] file(String name) throws IOException {
        if (locations == null) {
            throw new IOException("the game has not begun to load pictures");
        }
        GameLanguage.loadAsTheGame();
        try {
            Object from = files();
            Object location = location(name);
            for (Method method : from.getClass().getMethods()) {
                Class<?>[] parameters = method.getParameterTypes();
                boolean isOptional = method.getReturnType() == Optional.class;
                if (parameters.length == 1 && parameters[0].isInstance(location)
                        && (isOptional || opens(method.getReturnType()) != null)) {
                    Object found = method.invoke(from, location);
                    Object resource = isOptional ? ((Optional<?>) found).orElse(null) : found;
                    return resource == null ? null : read((InputStream) opens(resource.getClass()).invoke(resource));
                }
            }
            throw new NoSuchMethodException("the game has its files in another way");
        } catch (InvocationTargetException problem) {
            if (problem.getCause() instanceof FileNotFoundException) {
                // Until 1.18 the game has no other way to say so.
                return null;
            }
            throw new IOException(problem.getCause());
        } catch (ReflectiveOperationException changed) {
            throw new IllegalStateException(changed);
        }
    }

    /** What opens a file of the game's; null when {@code type} is no such file. */
    private static Method opens(Class<?> type) {
        for (Method method : type.getMethods()) {
            if (method.getReturnType() == InputStream.class && method.getParameterCount() == 0) {
                return method;
            }
        }
        return null;
    }

    @Override
    public void changed(String name) {
        run(() -> {
            if (name.indexOf(':') > 0 && !byName.containsKey(name) && textures().containsKey(location(name))) {
                // It was loaded before anybody knew that there is another one.
                byName.put(name, new Place(name, null));
            }
            for (Place place : places()) {
                if (!place.name.equals(name) || inUse(place) == null) {
                    continue;
                }
                if (pictures.has(name)) {
                    place.isLate = place.isReadingOurs;
                    read(place, true);
                } else {
                    settle(place);
                }
            }
        });
    }

    // Called by our own keys and settings.

    /** Somebody has turned some on or off. */
    public static void show(Set<PictureKind> kinds) {
        GameTextures textures = on;
        if (textures != null && textures.pictures.turn(kinds)) {
            textures.run(textures::settleAll);
        }
    }

    /** Somebody may want to see the originals in a moment. */
    public static void prepareOriginals() {
        GameTextures textures = on;
        if (textures != null) {
            textures.run(() -> {
                for (Place place : textures.places()) {
                    if (place.isOurs && place.other == null && textures.inUse(place) != null) {
                        textures.read(place, false);
                    }
                }
            });
        }
    }

    /** Everything as it was made, for as long as somebody looks at it. */
    public static void showOriginals(boolean isHeld) {
        GameTextures textures = on;
        if (textures != null) {
            textures.isHeld = isHeld;
            textures.run(textures::settleAll);
        }
    }

    /** The game reads all its packs again, and with them everything it has loaded by its name. */
    public static void forget() {
        GameTextures textures = on;
        if (textures != null) {
            textures.run(() -> {
                textures.turn++;
                for (Place place : textures.byName.values()) {
                    Object old = place.other;
                    place.other = null;
                    place.isLate = false;
                    place.set(true, false);
                    place.set(false, false);
                    free(old);
                }
            });
        }
    }

    // The rest only on the game's thread.

    private List<Place> places() throws ReflectiveOperationException {
        for (Place place : ofMenus) {
            if (place.menu.get() == null) {
                ofMenus.remove(place);
                free(place.other);
            }
        }
        List<Place> all = new ArrayList<>(byName.values());
        all.addAll(ofMenus);
        return all;
    }

    private void settleAll() throws ReflectiveOperationException {
        for (Place place : places()) {
            settle(place);
        }
    }

    /** Has the game go on with the one of the two that should be seen now. */
    private void settle(Place place) throws ReflectiveOperationException {
        boolean wantsOurs = isWanted(place.name) && pictures.has(place.name);
        Object now = place.isOurs == wantsOurs ? null : inUse(place);
        if (now == null) {
            return;
        }
        if (place.other == null) {
            if (!wantsOurs || pictures.isDrawn(place.name)) {
                read(place, wantsOurs);
            }
            return;
        }
        textures().put(location(place), place.other);
        place.other = now;
        place.isOurs = wantsOurs;
    }

    /** What the game has there now; null when it has let go of it. */
    private Object inUse(Place place) throws ReflectiveOperationException {
        Object location = location(place);
        return location == null ? null : textures().get(location);
    }

    private Object location(Place place) throws ReflectiveOperationException {
        if (place.menu == null) {
            return location(place.name);
        }
        Object texture = place.menu.get();
        if (texture == null || (boolean) texture.getClass().getMethod("isClosed").invoke(texture)) {
            return null;
        }
        return texture.getClass().getMethod("getResourceLocation").invoke(texture);
    }

    private Object location(String name) throws ReflectiveOperationException {
        int colon = name.indexOf(':');
        return locations.of(name.substring(0, colon), name.substring(colon + 1));
    }

    /** Reads one of the two beside the game, and has it take its place when it is there. */
    private void read(Place place, boolean wantsOurs) throws ReflectiveOperationException {
        if (!place.begin(wantsOurs)) {
            return;
        }
        if (place.menu != null) {
            beside.execute(() -> readOfMenu(place, wantsOurs));
            return;
        }
        int began = turn;
        Reading reading = new Reading(wantsOurs);
        Object from = files();
        loading.read(from, location(place.name), work -> beside.execute(() -> reading.during(() -> {
            work.run();
            return null;
        }))).whenComplete((read, failed) -> run(() -> {
            Object texture = failed == null ? reading.during(() -> loading.take(from, read)) : null;
            boolean isRight = reading.isOurs == wantsOurs && began == turn;
            if (!isRight) {
                free(texture);
            }
            if (began == turn) {
                end(place, isRight ? texture : null, wantsOurs);
            }
        }));
    }

    /** The same for a file the game has no name for. Not on the game's thread. */
    private void readOfMenu(Place place, boolean wantsOurs) {
        Object image = null;
        try {
            byte[] original = pictures.original(place.name);
            byte[] file = original == null || !wantsOurs ? original : choose(place.name, original, true);
            if (file != null) {
                image = image(new ByteArrayInputStream(file));
            }
        } catch (IOException | ReflectiveOperationException unreadable) {
            // What is there stays.
        }
        Object read = image;
        run(() -> end(place, read == null ? null : Loading.ofImage(read), wantsOurs));
    }

    private static Object image(InputStream file) throws ReflectiveOperationException {
        for (Method method : Names.type("image", GameLanguage.game()).getMethods()) {
            if (Modifier.isStatic(method.getModifiers()) && method.getReturnType() == method.getDeclaringClass()
                    && Arrays.equals(method.getParameterTypes(), new Class<?>[] {InputStream.class})) {
                return method.invoke(null, file);
            }
        }
        throw new NoSuchMethodException("the game reads its pictures in another way");
    }

    /** @param texture null when there is none, or not the one that was wanted */
    private void end(Place place, Object texture, boolean isOurs) throws ReflectiveOperationException {
        place.set(isOurs, false);
        Object now = inUse(place);
        if (isOurs && place.isLate) {
            place.isLate = false;
            free(texture);
            read(place, true);
        } else if (texture == null || now == null) {
            free(texture);
        } else if (place.isOurs == isOurs) {
            textures().put(location(place), texture);
            free(now);
        } else {
            free(place.other);
            place.other = texture;
            settle(place);
        }
    }

    private static void free(Object texture) throws ReflectiveOperationException {
        if (texture == null) {
            return;
        }
        for (Method method : texture.getClass().getMethods()) {
            if (Names.is("texture.release", method.getName()) && method.getParameterCount() == 0) {
                method.invoke(texture);
                return;
            }
        }
    }

    private Map<Object, Object> textures() throws ReflectiveOperationException {
        if (textures == null) {
            textures = findTextures();
        }
        return textures;
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> findTextures() throws ReflectiveOperationException {
        Object textures = theOne("textures");
        for (Class<?> type = textures.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Names.is("textures.by-name", field.getName())) {
                    field.setAccessible(true);
                    return (Map<Object, Object>) field.get(textures);
                }
            }
        }
        throw new NoSuchFieldException("the game keeps its textures in another way");
    }

    private Object files() throws ReflectiveOperationException {
        if (files == null) {
            files = theOne("resources");
        }
        return files;
    }

    /** What the game has one of, by its type. */
    private static Object theOne(String place) throws ReflectiveOperationException {
        Object game = GameLanguage.game();
        for (Method method : game.getClass().getMethods()) {
            if (method.getParameterCount() == 0 && Names.is(place, method.getReturnType().getName())) {
                return method.invoke(game);
            }
        }
        throw new NoSuchMethodException("the game has no " + place);
    }

    private interface Action {
        void run() throws ReflectiveOperationException;
    }

    /** On the game's thread. Where the game is another one than we know, only what it loads from now on is changed. */
    private void run(Action action) {
        GameLanguage.run(() -> {
            if (isBroken || locations == null) {
                return;
            }
            try {
                action.run();
            } catch (ReflectiveOperationException | RuntimeException problem) {
                isBroken = true;
                log.warn("pictures change only when the game loads them", problem);
            }
        });
    }
}
