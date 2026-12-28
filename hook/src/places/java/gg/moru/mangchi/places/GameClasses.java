package gg.moru.mangchi.places;

import gg.moru.mangchi.hook.Rewriting;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The game's classes as a loader would have them, and with us in them. Its libraries are not needed: none of it runs. */
final class GameClasses extends ClassLoader implements AutoCloseable {
    private static final String OURS = "gg/moru/mangchi/";
    private static final int NEWEST = (int) Float.parseFloat(System.getProperty("java.class.version"));

    private final List<FileSystem> open = new ArrayList<>();
    /** Folders with classes, the first over the later ones; the last is the game's own jar. */
    private final List<Path> places = new ArrayList<>();
    /** The jar that each class of a mod is in. */
    private final Map<String, Path> mods = new HashMap<>();
    private final Map<Path, ZipFile> opened = new HashMap<>();
    private final GameNames names;
    private final Rewriting rewriting;
    private final Map<String, byte[]> changed = new HashMap<>();
    /** Classes of ours that stand among the game's; nobody rewrites those. */
    private final Map<String, byte[]> ours = new HashMap<>();
    /** Libraries' classes that others extend, which so can't be interfaces. */
    private final Set<String> extended = new HashSet<>();

    GameClasses(Path jar, Path names, List<Path> over, Rewriting rewriting) throws IOException {
        super(GameClasses.class.getClassLoader());
        for (Path place : over) {
            Path classes = opened(place);
            places.add(classes);
            try (Stream<Path> files = Files.walk(classes)) {
                for (Path file : (Iterable<Path>) files.filter(one -> one.toString().endsWith(".class"))::iterator) {
                    lookAbove(Files.readAllBytes(file));
                }
            }
        }
        places.add(opened(jar));
        this.names = new GameNames(names, this::own);
        this.rewriting = rewriting;
    }

    /** What of the libraries is a class can only be seen from who extends it. */
    void lookAbove(Collection<String> types) {
        for (String type : types) {
            lookAbove(find(type));
        }
    }

    private void lookAbove(byte[] bytes) {
        extended.add(String.valueOf(new ClassReader(bytes).getSuperName()));
    }

    /** All of it as it is without us. */
    GameClasses unchanged() {
        return new GameClasses(this);
    }

    private GameClasses(GameClasses changed) {
        super(GameClasses.class.getClassLoader());
        places.addAll(changed.places);
        mods.putAll(changed.mods);
        extended.addAll(changed.extended);
        names = changed.names;
        rewriting = null;
    }

    private Path opened(Path jar) throws IOException {
        if (Files.isDirectory(jar)) {
            return jar;
        }
        FileSystem files = FileSystems.newFileSystem(jar, (ClassLoader) null);
        open.add(files);
        return files.getPath("/");
    }

    /** A class of the game's own jar, by the name it has there. */
    private ClassReader own(String hidden) {
        byte[] type = read(places.get(places.size() - 1), hidden);
        return type == null ? null : new ClassReader(type);
    }

    private static byte[] read(Path place, String type) {
        Path file = place.resolve(type + ".class");
        try (InputStream bytes = Files.exists(file) ? Files.newInputStream(file) : null) {
            return bytes == null ? null : bytes.readAllBytes();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    /** By its name at run time; null for one that is no class of the game. */
    byte[] find(String type) {
        if (ours.containsKey(type)) {
            return ours.get(type);
        }
        for (Path place : places.subList(0, places.size() - 1)) {
            byte[] found = read(place, type);
            if (found != null) {
                // Forge's own for 1.12.2 have the game's hidden names until they are loaded.
                return type.startsWith("net/minecraftforge/") ? renamed(new ClassReader(found)) : found;
            }
        }
        ClassReader own = own(names.hidden(type));
        return own == null ? ofMods(type) : renamed(own);
    }

    private byte[] renamed(ClassReader type) {
        ClassWriter renamed = new ClassWriter(0);
        type.accept(new ClassRemapper(renamed, names), 0);
        return renamed.toByteArray();
    }

    void add(String type, byte[] bytes) {
        ours.put(type, bytes);
    }

    /** A file of the mod itself. */
    byte[] resource(String name) {
        try (InputStream file = GameClasses.class.getClassLoader().getResourceAsStream(name)) {
            return file.readAllBytes();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    boolean has(String type) {
        return find(type) != null;
    }

    /**
     * Has the mods in a folder there too, and the jars in them.
     *
     * @return those of their classes that are wanted
     */
    Set<String> addMods(Path folder, Predicate<String> isWanted) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return add(files.filter(file -> file.toString().endsWith(".jar")).sorted().collect(Collectors.toList()), isWanted);
        }
    }

    /** The first jar that has a class is the one it is taken from. */
    Set<String> add(List<Path> jars, Predicate<String> isWanted) throws IOException {
        Set<String> wanted = new TreeSet<>();
        while (!jars.isEmpty()) {
            Path jar = jars.remove(0);
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                for (ZipEntry entry : Collections.list(zip.entries())) {
                    String path = entry.getName();
                    if (path.matches("META-INF/jar(s|jar)/[^/]+\\.jar")) {
                        Path inner = Files.createTempFile("mangchi-places", ".jar");
                        inner.toFile().deleteOnExit();
                        Files.copy(zip.getInputStream(entry), inner, StandardCopyOption.REPLACE_EXISTING);
                        jars.add(inner);
                    } else if (path.endsWith(".class") && !path.startsWith("META-INF/") && !path.startsWith("java/")) {
                        // Java lets nobody define classes of its own packages, though some mods bring them.
                        String type = path.substring(0, path.length() - 6);
                        if (mods.putIfAbsent(type, jar) == null && isWanted.test(type)) {
                            wanted.add(type);
                        }
                    }
                }
            }
        }
        return wanted;
    }

    private byte[] ofMods(String type) {
        Path jar = mods.get(type);
        try {
            if (jar == null) {
                return null;
            }
            ZipFile zip = opened.get(jar);
            if (zip == null) {
                zip = new ZipFile(jar.toFile());
                opened.put(jar, zip);
            }
            try (InputStream bytes = zip.getInputStream(zip.getEntry(type + ".class"))) {
                return bytes.readAllBytes();
            }
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    boolean isChanged(String type) {
        return changed.containsKey(type);
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> known = findLoadedClass(name);
            if (known != null) {
                return known;
            }
            if (name.startsWith("java.") || name.startsWith("gg.moru.mangchi.")) {
                return super.loadClass(name, resolve);
            }
            // Not even what the game and we both have a copy of: here it is only about the game's.
            try {
                return find(name.replace('.', '/')) == null ? getPlatformClassLoader().loadClass(name) : findClass(name);
            } catch (ClassNotFoundException ofALibrary) {
                return findClass(name);
            }
        }
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        if (name.startsWith("java.")) {
            // One of a later Java.
            throw new ClassNotFoundException(name);
        }
        String type = name.replace('.', '/');
        byte[] bytes = find(type);
        if (bytes == null) {
            bytes = stub(type);
        } else if (!ours.containsKey(type)) {
            bytes = changed(type, bytes);
            if (type.startsWith("net/minecraft/") || type.startsWith("com/mojang/")) {
                bytes = opened(bytes);
            }
        }
        // Java reads no classes that are made for a later one. What is in them has been the same since Java 17.
        if ((bytes[7] & 0xFF) > NEWEST) {
            bytes[7] = (byte) NEWEST;
        }
        String above = new ClassReader(bytes).getSuperName();
        if (above != null) {
            extended.add(above);
        }
        return defineClass(name, bytes, 0, bytes.length);
    }

    private byte[] changed(String type, byte[] bytes) {
        byte[] now = rewriting == null ? bytes : rewriting.rewrite(type, bytes);
        if (now != bytes) {
            changed.put(type, now);
        }
        return now;
    }

    /** Mods have a loader take the "final" from what they want to have in another way. */
    private static byte[] opened(byte[] bytes) {
        ClassWriter open = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, open) {
            @Override
            public void visit(int version, int access, String name, String signature, String above, String[] faces) {
                super.visit(version, access & ~Opcodes.ACC_FINAL, name, signature, above, faces);
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] thrown) {
                return super.visitMethod(access & ~Opcodes.ACC_FINAL, name, desc, signature, thrown);
            }
        }, 0);
        return open.toByteArray();
    }

    /** Stands for a class of a library. To the verifier anything may be an interface, so it asks nothing about that. */
    private byte[] stub(String type) {
        ClassWriter stub = new ClassWriter(0);
        // What the game catches is the one thing that has to be what it says.
        boolean isThrown = type.endsWith("Exception") || type.endsWith("Error");
        int kind = isThrown || extended.contains(type) ? Opcodes.ACC_SUPER : Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
        stub.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | kind, type, null, isThrown ? "java/lang/RuntimeException" : "java/lang/Object", null);
        stub.visitEnd();
        return stub.toByteArray();
    }

    /** What a class now calls of ours that we don't have: Java itself finds that only when it gets there. */
    List<String> wrongCalls(String type) {
        List<String> wrong = new ArrayList<>();
        byte[] bytes = changed.get(type);
        if (bytes == null) {
            return wrong;
        }
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG);
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) at;
                    check(call.owner, call.name, call.desc, wrong);
                } else if (at instanceof InvokeDynamicInsnNode) {
                    Handle link = ((InvokeDynamicInsnNode) at).bsm;
                    check(link.getOwner(), link.getName(), link.getDesc(), wrong);
                }
            }
        }
        return wrong;
    }

    private static void check(String owner, String name, String desc, List<String> wrong) {
        if (!owner.startsWith(OURS)) {
            return;
        }
        try {
            Class<?> ours = Class.forName(owner.replace('/', '.'), false, GameClasses.class.getClassLoader());
            for (Method method : ours.getDeclaredMethods()) {
                boolean isSame = method.getName().equals(name) && Type.getMethodDescriptor(method).equals(desc);
                if (isSame && Modifier.isPublic(method.getModifiers()) && Modifier.isPublic(ours.getModifiers())) {
                    return;
                }
            }
        } catch (ClassNotFoundException missing) {
            // Said below.
        }
        wrong.add("calls " + owner + "." + name + desc + ", which isn't there or not public");
    }

    @Override
    public void close() throws IOException {
        for (FileSystem files : open) {
            files.close();
        }
        for (ZipFile zip : opened.values()) {
            zip.close();
        }
    }
}
