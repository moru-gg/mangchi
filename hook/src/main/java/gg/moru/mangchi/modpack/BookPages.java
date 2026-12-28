package gg.moru.mangchi.modpack;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.core.Pack;
import gg.moru.mangchi.core.PageTexts;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.text.GameLanguage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** Pages of guide books: from our pack where a mod does not look, and anew when there are others. */
public final class BookPages {
    /** Who has read books for the game, with the packs they are from and a profiler. */
    private static final Map<Object, Object[]> READERS = new ConcurrentHashMap<>();

    private static volatile Log log;
    /** Our pack, for books that are read without the game's: some of Patchouli's until 1.19. */
    private static volatile Supplier<Pack> pack = () -> null;
    /** One of these; null while none has been read. */
    private static volatile Object old;

    /** By the file of a page of ours that a book has read how to open the English one. */
    private static final Map<String, Page> ENGLISH = new ConcurrentHashMap<>();
    /** What they say, by what ours say; null until somebody asks. */
    private static volatile Map<String, String> texts;

    private interface Page {
        Object open() throws Throwable;
    }

    private BookPages() {}

    static void start(Log log) {
        BookPages.log = log;
    }

    public static void from(Supplier<Pack> pack) {
        BookPages.pack = pack;
    }

    /** Called by whatever reads guide books when the game has read its packs. */
    public static void read(Object reader, Object packs, Object profiler) {
        READERS.put(reader, new Object[] {packs, profiler});
    }

    /** There are other pages. Books keep theirs until the game reads all of its packs again, which takes a minute. */
    public static void readAgain() {
        Object old = BookPages.old;
        if (READERS.isEmpty() && old == null) {
            return;
        }
        // After the language, which has the titles of some.
        GameLanguage.beside(() -> {
            READERS.forEach((reader, from) -> {
                try {
                    Object pages = method(reader, "reader.prepare", 2).invoke(reader, from);
                    Method apply = method(reader, "reader.apply", 3);
                    GameLanguage.run(() -> {
                        try {
                            apply.invoke(reader, pages, from[0], from[1]);
                            if (Names.is("patchouli-packs", reader.getClass().getName())) {
                                openAgain(reader);
                            }
                        } catch (ReflectiveOperationException | RuntimeException | LinkageError problem) {
                            stay(problem);
                        }
                    });
                } catch (ReflectiveOperationException | RuntimeException | LinkageError problem) {
                    stay(problem);
                }
            });
            if (old != null) {
                GameLanguage.run(() -> {
                    try {
                        openAgain(old);
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError problem) {
                        stay(problem);
                    }
                });
            }
        });
    }

    static void stay(Throwable problem) {
        Throwable cause = problem instanceof InvocationTargetException ? problem.getCause() : problem;
        log.warn("guide books stay as they are until the next start", cause);
    }

    /** Of those with this name and that many parameters the one that the game calls, which knows no types. */
    private static Method method(Object of, String place, int parameters) throws NoSuchMethodException {
        for (Class<?> type = of.getClass(); type != null; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                boolean isGeneral = parameters == 2 || method.getParameterCount() == 3 && method.getParameterTypes()[0] == Object.class;
                if (Names.is(place, method.getName()) && method.getParameterCount() == parameters && isGeneral) {
                    method.setAccessible(true);
                    return method;
                }
            }
        }
        throw new NoSuchMethodException(of.getClass() + " has no " + place);
    }

    /**
     * Patchouli makes its books from what it has read when a world opens, and in one that is open when it is told to.
     * Until 1.12 it makes them once, as the game starts.
     */
    private static void openAgain(Object ofPatchouli) throws ReflectiveOperationException {
        if (Names.get("game.level") != null && !isInWorld()) {
            return;
        }
        Class<?> books = Names.type("patchouli-books", ofPatchouli);
        Object registry = books.getField("INSTANCE").get(null);
        for (Method method : books.getMethods()) {
            if (method.getName().equals("reload")) {
                // Until 1.19 it asks whether only those in resource packs are meant.
                method.invoke(registry, method.getParameterCount() == 0 ? new Object[0] : new Object[] {false});
                return;
            }
        }
        throw new NoSuchMethodException(books + ".reload");
    }

    private static boolean isInWorld() throws ReflectiveOperationException {
        Object game = GameLanguage.game();
        for (Field field : game.getClass().getFields()) {
            if (Names.is("game.level", field.getName())) {
                return field.get(game) != null;
            }
        }
        return false;
    }

    /**
     * Called by Patchouli where a book in the game folder has no page, such as one in another language than
     * English.
     *
     * @return that page from the resource packs, where all other books are; null when there is none
     */
    public static Object inPacks(Object book, Object file) {
        try {
            Class<?> type = Names.type("patchouli-packs", book);
            for (Method method : type.getMethods()) {
                if (method.getName().equals("loadJson") && method.getParameterCount() == 2) {
                    return method.invoke(type.getField("INSTANCE").get(null), book, file);
                }
            }
            throw new NoSuchMethodException(type + ".loadJson");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError problem) {
            log.warn("books in the game folder stay in English", problem);
            return null;
        }
    }

    /** Links the call by which an old book opens one of its files; {@code patchouli} is what it called. */
    public static CallSite open(MethodHandles.Lookup caller, String name, MethodType type, MethodHandle patchouli)
            throws ReflectiveOperationException {
        MethodType plain = MethodType.methodType(Object.class, Object.class, Object.class, Object.class);
        MethodHandle open = MethodHandles.lookup()
                .findStatic(BookPages.class, "open", plain.insertParameterTypes(0, MethodHandle.class));
        return new ConstantCallSite(open.bindTo(patchouli.asType(plain)).asType(type));
    }

    /** @param english the same file in English, which is what the book falls back to */
    static Object open(MethodHandle patchouli, Object book, Object file, Object english) throws Throwable {
        old = book;
        InputStream page = page(file);
        if (page == null) {
            return (Object) patchouli.invokeExact(book, file, english);
        }
        remember(file, () -> (Object) patchouli.invokeExact(book, english, english));
        return page;
    }

    private static void remember(Object file, Page english) {
        ENGLISH.put(file.toString(), english);
        texts = null;
    }

    /** What the English book says where ours says {@code text}; null when no page of ours does. */
    public static String english(String text) {
        return english().get(text);
    }

    /**
     * For as long as the original is shown, as a book keeps its pages the way they were when it was read. The first time
     * it takes longer than a frame.
     *
     * @return what the English books say, by what ours say there
     */
    public static Map<String, String> english() {
        Map<String, String> known = texts;
        if (known == null) {
            Map<String, String> all = new HashMap<>();
            ENGLISH.forEach((file, page) -> {
                try (InputStream ours = page(file); InputStream english = file(page.open())) {
                    if (ours != null && english != null) {
                        all.putAll(PageTexts.english(ours, english));
                    }
                } catch (Throwable problem) {
                    log.warn(file + " is only there in one language", problem);
                }
            });
            texts = known = all;
        }
        return known;
    }

    /** A page as Patchouli has it: the file itself, from 1.18 on what is in it, and since 1.20 that and who has added it. */
    private static InputStream file(Object page) throws ReflectiveOperationException {
        if (page == null || page instanceof InputStream) {
            return (InputStream) page;
        }
        Object json = page;
        for (Method method : page.getClass().getMethods()) {
            json = method.getName().equals("json") ? method.invoke(page) : json;
        }
        return new ByteArrayInputStream(json.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** Ours; null when there is none. */
    private static InputStream page(Object file) {
        Pack pack = BookPages.pack.get();
        String path = "assets/" + file.toString().replace(':', '/');
        return pack != null && pack.has(path) ? pack.open(path) : null;
    }

    /** Links the call by which a book has one of its pages read, until 1.19; {@code patchouli} is what it called. */
    public static CallSite load(MethodHandles.Lookup caller, String name, MethodType type, MethodHandle patchouli)
            throws ReflectiveOperationException {
        MethodHandle read = caller.findStatic(
                type.parameterType(0), "streamToJson", MethodType.methodType(type.returnType(), InputStream.class));
        MethodType plain = MethodType.methodType(Object.class, Object[].class);
        int count = type.parameterCount();
        MethodHandle load = MethodHandles.lookup().findStatic(BookPages.class, "load",
                plain.insertParameterTypes(0, MethodHandle.class, MethodHandle.class));
        return new ConstantCallSite(MethodHandles.insertArguments(load, 0,
                patchouli.asSpreader(Object[].class, count).asType(plain),
                read.asType(MethodType.methodType(Object.class, InputStream.class)))
                .asCollector(Object[].class, count).asType(type));
    }

    /** @param arguments what reads the book, the book, the file and the same in English */
    static Object load(MethodHandle patchouli, MethodHandle read, Object[] arguments) throws Throwable {
        InputStream page = page(arguments[2]);
        if (page != null) {
            try {
                Object ours = (Object) read.invokeExact(page);
                Object[] english = {arguments[0], arguments[1], arguments[3], null};
                remember(arguments[2], () -> (Object) patchouli.invokeExact(english));
                return ours;
            } catch (IOException | RuntimeException damaged) {
                // Patchouli would show nothing of the whole book.
                log.warn(arguments[2] + " stays as it is", damaged);
            }
        }
        return (Object) patchouli.invokeExact(arguments);
    }

    /**
     * Links the call by which a book has one of its pages read since 1.20, where each reader finds ours by itself.
     *
     * @param type with the same page in English as one more at the end
     */
    public static CallSite find(MethodHandles.Lookup caller, String name, MethodType type, MethodHandle patchouli)
            throws ReflectiveOperationException {
        MethodType plain = MethodType.methodType(Object.class, Object.class, Object.class, Object.class);
        MethodHandle find = MethodHandles.lookup().findStatic(BookPages.class, "find",
                plain.appendParameterTypes(Object.class).insertParameterTypes(0, MethodHandle.class));
        return new ConstantCallSite(find.bindTo(patchouli.asType(plain)).asType(type));
    }

    static Object find(MethodHandle patchouli, Object reader, Object book, Object file, Object english) throws Throwable {
        Object page = (Object) patchouli.invokeExact(reader, book, file);
        if (page != null) {
            remember(file, () -> (Object) patchouli.invokeExact(reader, book, english));
        }
        return page;
    }
}
