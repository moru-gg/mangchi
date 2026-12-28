package gg.moru.mangchi.pack;

import gg.moru.mangchi.core.About;
import gg.moru.mangchi.core.Pack;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.font.GameFonts;
import gg.moru.mangchi.hook.Locations;
import gg.moru.mangchi.picture.GameTextures;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Our pack as one of the game's. On ModLauncher our classes lie below the game's and cannot name its types,
 * and every loader has other names for their methods; so this answers a method by its parameters.
 */
public final class BuiltInPack implements InvocationHandler {
    /** Where the game has the packs of a person and those of servers. A world brings its own as {@code resources.zip}. */
    private static final List<String> FOLDERS = Arrays.asList("resourcepacks", "server-resource-packs");

    private static volatile Supply supply;

    private final Supply translations;
    /** All other packs, the game's own first, for what the game wants to know of a pack beyond its files. */
    private final List<Object> others;
    private final Map<Method, Answer> answers = new ConcurrentHashMap<>();
    private volatile Locations locations;
    private volatile Set<Object> namespaces;

    private BuiltInPack(Supply translations, List<Object> others) {
        this.translations = translations;
        this.others = others;
    }

    public static void from(Supply translations) {
        supply = translations;
    }

    /**
     * Called by the game with the packs it is about to read, the last of them on top.
     *
     * @return the same with ours above the game and the mods, and below what the person has put on top
     */
    public static List<Object> among(List<Object> packs) {
        Supply translations = supply;
        if (translations == null || packs.isEmpty()) {
            return packs;
        }
        GameTextures.forget();
        GameFonts.reading();
        try {
            translations.await();
            Class<?> type = packInterface(packs.get(0).getClass());
            Method id = null;
            for (Method method : type.getMethods()) {
                if (Answer.of(method) == Answer.ID) {
                    id = method;
                }
            }
            // Some of a person's are below the mods: those in the options of a modpack that name none of the loader's.
            int place = packs.size();
            while (place > 0 && isSomebodys((String) id.invoke(packs.get(place - 1)), packs.get(place - 1))) {
                place--;
            }
            List<Object> all = new ArrayList<>(packs);
            BuiltInPack ours = new BuiltInPack(translations, new ArrayList<>(packs));
            all.add(place, Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, ours));
            return all;
        } catch (Throwable problem) {
            translations.getLog().warn("the game does not take our pack", problem);
            return packs;
        }
    }

    /** The pack of a person, or of the server he is on. */
    private static boolean isSomebodys(String id, Object pack) throws IllegalAccessException {
        if (id.startsWith("file/") || id.equals("server") || id.startsWith("server/")) {
            return true;
        }
        // Until 1.19.2 all of these go by the name of their file alone, and so do those that a mod has beside them.
        File file = fileOf(pack);
        if (file == null || !file.getName().equals(id)) {
            return false;
        }
        File folder = file.getAbsoluteFile().getParentFile();
        return id.equals("resources.zip") || folder != null && FOLDERS.contains(folder.getName());
    }

    private static File fileOf(Object pack) throws IllegalAccessException {
        for (Class<?> type = pack.getClass(); type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getType() == File.class && !Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    return (File) field.get(pack);
                }
            }
        }
        return null;
    }

    /** Called by the game with what it now reads its packs with: a ReloadInstance, which tells when it is done. */
    public static void reading(Object reload) {
        Supply translations = supply;
        try {
            for (Method method : reload.getClass().getMethods()) {
                if (method.getParameterCount() == 0 && CompletableFuture.class.isAssignableFrom(method.getReturnType())) {
                    ((CompletableFuture<?>) method.invoke(reload)).whenComplete((done, failed) -> {
                        GameFonts.read();
                        translations.gameIsUp();
                    });
                }
            }
        } catch (Throwable problem) {
            translations.getLog().warn("cannot see when the game is up", problem);
        }
    }

    /** PackResources: what every pack implements, can be closed, and opens a file. */
    private static Class<?> packInterface(Class<?> pack) {
        for (Class<?> type = pack; type != null; type = type.getSuperclass()) {
            for (Class<?> candidate : type.getInterfaces()) {
                if (AutoCloseable.class.isAssignableFrom(candidate)
                        && Arrays.stream(candidate.getMethods()).map(Answer::of).anyMatch(Answer.FILE::equals)) {
                    return candidate;
                }
            }
        }
        throw new IllegalStateException(pack + " is no pack");
    }

    @Override
    @SuppressWarnings("unchecked")
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        switch (answers.computeIfAbsent(method, Answer::of)) {
            case ID: case TEXT:
                return About.ID;
            case EQUALS:
                return proxy == args[0];
            case HASH:
                return System.identityHashCode(proxy);
            case ROOT_FILE:
                return file(method.getReturnType(), args[0] instanceof String[]
                        ? String.join("/", (String[]) args[0]) : (String) args[0]);
            case FILE:
                return isAssets(args[0]) ? file(method.getReturnType(), path(args[1].toString())) : null;
            case HAS:
                return isAssets(args[0]) && has(path(args[1].toString()));
            case LIST:
                if (isAssets(args[0])) {
                    list((String) args[1], (String) args[2], args[3]);
                }
                return null;
            case LISTED:
                return isAssets(args[0])
                        ? listed((String) args[1], (String) args[2], (Predicate<Object>) args[args.length - 1], args.length == 5)
                        : new ArrayList<>();
            case NAMESPACES:
                return isAssets(args[0]) ? namespaces(method, args) : new HashSet<>();
            case LOCATION:
                return location(method);
            case ABOUT:
                return about(args[0]);
            case DEFAULT:
                try {
                    return InvocationHandler.class
                            .getMethod("invokeDefault", Object.class, Method.class, Object[].class)
                            .invoke(null, proxy, method, args);
                } catch (NoSuchMethodException oldJava) {
                    // With one like that comes a Forge that only asks whether a pack is hidden.
                    return method.getReturnType() == boolean.class ? false : null;
                }
            default:
                return null;
        }
    }

    private enum Answer {
        ID, TEXT, EQUALS, HASH, ROOT_FILE, FILE, HAS, LIST, LISTED, NAMESPACES, LOCATION, ABOUT, DEFAULT, NOTHING;

        static Answer of(Method method) {
            Class<?>[] parameters = method.getParameterTypes();
            Class<?> result = method.getReturnType();
            if (method.getDeclaringClass() == Object.class) {
                return parameters.length == 1 ? EQUALS : result == int.class ? HASH : TEXT;
            }
            if (Modifier.isStatic(method.getModifiers())) {
                return NOTHING;
            }
            if (parameters.length == 0 && result == String.class) {
                return ID;
            }
            if (method.isDefault()) {
                return DEFAULT;
            }
            if (parameters.length == 0) {
                return result == void.class ? NOTHING : LOCATION;
            }
            if (parameters.length == 1) {
                boolean isPath = parameters[0] == String[].class || parameters[0] == String.class;
                return isPath ? ROOT_FILE : result == Set.class ? NAMESPACES : result == Object.class ? ABOUT : NOTHING;
            }
            if (parameters.length == 2) {
                return result == boolean.class ? HAS : FILE;
            }
            return result == Collection.class ? LISTED : LIST;
        }
    }

    private static boolean isAssets(Object packType) {
        return ((Enum<?>) packType).name().equals("CLIENT_RESOURCES");
    }

    /** {@code create:lang/ko_kr.json} is {@code assets/create/lang/ko_kr.json}. */
    private static String path(String location) {
        int colon = location.indexOf(':');
        return "assets/" + location.substring(0, colon) + "/" + location.substring(colon + 1);
    }

    private boolean has(String path) {
        Pack pack = translations.getPack();
        return pack != null && pack.has(path);
    }

    /**
     * What opens a file, as the game's one-method interface for that; null when there is no such file. Until 1.19.2
     * it is the open file itself.
     */
    private Object file(Class<?> supplier, String path) throws FileNotFoundException {
        Pack pack = translations.getPack();
        boolean isThere = pack != null && pack.has(path);
        if (supplier == InputStream.class) {
            if (!isThere) {
                throw new FileNotFoundException(path);
            }
            return pack.open(path);
        }
        if (!isThere) {
            return null;
        }
        return Proxy.newProxyInstance(supplier.getClassLoader(), new Class<?>[] {supplier}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return method.invoke(path, args);
            }
            InputStream file = pack.open(path);
            return file;
        });
    }

    @SuppressWarnings("unchecked")
    private void list(String namespace, String folder, Object output) throws ReflectiveOperationException, FileNotFoundException {
        Pack pack = translations.getPack();
        if (pack == null) {
            return;
        }
        String root = "assets/" + namespace + "/";
        for (String path : pack.under(root + folder + "/")) {
            Method files = fileMethod(output);
            Object location = locationOf(files.getParameterTypes()[1], namespace, path.substring(root.length()));
            ((BiConsumer<Object, Object>) output).accept(location, file(files.getReturnType(), path));
        }
    }

    private Method fileMethod(Object output) {
        for (Method method : packInterface(others.get(0).getClass()).getMethods()) {
            if (Answer.of(method) == Answer.FILE) {
                return method;
            }
        }
        throw new IllegalStateException("no way to open a file for " + output);
    }

    /**
     * What is in a folder, as a pack is asked for it until 1.19.2.
     *
     * @param wanted takes a file by its name alone until 1.18.2, and then by its location
     */
    private List<Object> listed(String namespace, String folder, Predicate<Object> wanted, boolean byName)
            throws ReflectiveOperationException {
        List<Object> found = new ArrayList<>();
        Pack pack = translations.getPack();
        if (pack == null) {
            return found;
        }
        String root = "assets/" + namespace + "/";
        for (String path : pack.under(root + folder + "/")) {
            Object location = locationOf(fileMethod(wanted).getParameterTypes()[1], namespace, path.substring(root.length()));
            if (wanted.test(byName ? path.substring(path.lastIndexOf('/') + 1) : location)) {
                found.add(location);
            }
        }
        return found;
    }

    private Object locationOf(Class<?> type, String namespace, String path) throws ReflectiveOperationException {
        Locations known = locations;
        if (known == null) {
            known = new Locations(type);
            locations = known;
        }
        return known.of(namespace, path);
    }

    /**
     * All there are. The game asks only once for what a pack may have a file, and a mod that has no translation
     * now may get one while the game runs. Some are only in packs that a mod adds later, as KubeJS does.
     */
    private Set<Object> namespaces(Method method, Object[] args) throws ReflectiveOperationException {
        Set<Object> all = namespaces;
        if (all == null) {
            all = new HashSet<>();
            all.add(About.ID);
            for (Object other : others) {
                all.addAll((Set<?>) method.invoke(other, args));
            }
            Pack pack = translations.getPack();
            if (pack != null) {
                all.addAll(pack.getNamespaces());
            }
            namespaces = all;
        }
        return all;
    }

    /**
     * What a pack says about itself, by sections. All there is in ours is which files below it the game passes over, and
     * that matters only from 26.3 on; the game asks in this way since 1.21.4.
     */
    private Object about(Object section) throws ReflectiveOperationException {
        Pack pack = translations.getPack();
        Class<?> type = section.getClass();
        if (pack == null || !type.getSimpleName().equals("MetadataSectionType")
                || !type.getMethod("name").invoke(section).equals("filter") || !pack.has("pack.mcmeta")) {
            return null;
        }
        ClassLoader game = type.getClassLoader();
        String text = new BufferedReader(new InputStreamReader(pack.open("pack.mcmeta"), StandardCharsets.UTF_8)).lines().collect(Collectors.joining());
        Object filter = Class.forName("com.google.gson.JsonParser", true, game).getMethod("parseString", String.class).invoke(null, text);
        filter = filter.getClass().getMethod("get", String.class).invoke(filter, "filter");
        if (filter == null) {
            return null;
        }
        Object codec = type.getMethod("codec").invoke(section);
        Object json = Class.forName("com.mojang.serialization.JsonOps", true, game).getField("INSTANCE").get(null);
        Class<?> decoder = Class.forName("com.mojang.serialization.Decoder", true, game);
        Class<?> values = Class.forName("com.mojang.serialization.DynamicOps", true, game);
        Object read = decoder.getMethod("parse", values, Object.class).invoke(codec, json, filter);
        return ((Optional<?>) Class.forName("com.mojang.serialization.DataResult", true, game).getMethod("result").invoke(read)).orElse(null);
    }

    /** Name, title and source of a pack, from 1.20.5 on: another pack's with our id. */
    private Object location(Method method) throws ReflectiveOperationException {
        Object other = method.invoke(others.get(0));
        Constructor<?> constructor = method.getReturnType().getConstructors()[0];
        Object[] values = Arrays.stream(constructor.getParameterTypes()).map(type -> {
            if (type == String.class) {
                return About.ID;
            }
            if (type == Optional.class) {
                return Optional.empty();
            }
            for (Method part : other.getClass().getMethods()) {
                if (part.getReturnType() == type && part.getParameterCount() == 0) {
                    try {
                        return part.invoke(other);
                    } catch (ReflectiveOperationException hidden) {
                        throw new IllegalStateException(hidden);
                    }
                }
            }
            throw new IllegalStateException("a pack's " + type);
        }).toArray();
        return constructor.newInstance(values);
    }
}
