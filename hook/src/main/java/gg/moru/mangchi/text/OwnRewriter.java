package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Finds where somebody sees what he or somebody else has written: a box to write in, a sign, the chat, the name of a world,
 * the places people have marked on their map. That may say the same as a text of the modpack, and stays what it is.
 */
public final class OwnRewriter implements ClassRewriter {
    /** As what a method of the game gets something that the player has written. */
    private static final List<String> GIVEN = Arrays.asList(Insert.STRING, "Ljava/util/List;", "Ljava/util/Optional;");
    /** What mods call the method that says what is in their own boxes. */
    private static final List<String> VALUES = Arrays.asList("getText", "getValue", "getString");

    private final List<String> places =
            Names.all("edit-box", "edit-lines", "book-editor", "sign-editor", "sign", "world-row", "server-row", "lan-row");
    /** A chest or something else with a lid, of which only one method says what it is called. */
    private final List<String> boxes = Names.all("box", "old-box-1", "old-box-2", "old-box-3", "old-box-4", "old-box-5");
    private final List<String> labels = Names.all("box.labels", "old-box-1.labels");
    /** What is in a box to write in, asked for by whoever has put that on the screen. */
    private final List<String> values = Names.all("edit-box.value", "edit-lines.value");
    /** Where the player gives something a name, and where his sign or his book goes to the server. */
    private final String anvil = Names.get("anvil");
    private final String anvilName = Names.get("anvil.name");
    private final String signUpdate = Names.get("sign-update");
    private final String bookUpdate = Names.get("book-update");
    /** Until 1.16 a book goes to the server as a whole, so its screen is asked for what is in it when that happens. */
    private final List<String> books = Names.get("book-editor.save") == null ? Names.all("old-book") : Names.all("book-editor");
    private final String save = Names.all("book-editor.save", "old-book.save").stream().findFirst().orElse(null);
    private final List<String> pages = Names.all("book-editor.pages", "old-book.pages");
    private final List<String> title = Names.all("book-editor.title", "old-book.title");
    /** In 1.12 one that is written and one that is read have the same screen. */
    private final String bookDraws = Names.get("old-book.draw");
    private final String isWritten = Names.get("old-book.is-written");
    /** Goes through a text with a key, and so through what is in the frame that this key is for. */
    private final String translatable = Names.get("translatable");
    private final String key = Names.get("translatable.key");
    /** Makes lines of a message for the chat. */
    private final String chat = Names.get("chat-lines");
    private final String wrap = Names.get("chat-lines.wrap");
    private final List<String> fonts = Names.all("font", "splitter", "graphics");

    OwnRewriter() {}

    public static ClassRewriter start(Supply translations) {
        Named.start(translations.getNamed(), translations::keepNamed);
        Chat.start(translations.getLog());
        return new OwnRewriter();
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return places.contains(type) || boxes.contains(type) || type.equals(anvil) || type.equals(signUpdate) || type.equals(bookUpdate) || type.equals(translatable) || books.contains(type)
                || type.equals(chat) || isForPlaces(type) || isBox(type);
    }

    /** {@code WaypointsIngameRenderer}, {@code DrawWayPointStep}, {@code WaystoneSelectionScreen} */
    private static boolean isForPlaces(String type) {
        int name = type.lastIndexOf('/') + 1;
        return type.indexOf("aypoint", name) >= 0 || type.indexOf("ayPoint", name) >= 0 || type.indexOf("aystone", name) >= 0;
    }

    /** {@code TextFieldWidget}, {@code SearchBox}. One that only shows something can be called that as well. */
    private static boolean isBox(String type) {
        if (type.startsWith("net/minecraft/") || type.startsWith("com/mojang/")) {
            return false;
        }
        String name = type.substring(type.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        return (name.contains("text") || name.contains("edit") || name.contains("search") || name.contains("input"))
                && (name.contains("box") || name.contains("field") || name.contains("area") || name.contains("editor"));
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (node.name.equals(translatable)) {
            return tellsOfMessages(node);
        }
        if (node.name.equals(chat)) {
            return tellsWhoSays(node);
        }
        boolean isKept = save != null && books.contains(node.name) && tellsBook(node);
        if (isKept && !places.contains(node.name)) {
            return true;
        }
        if (node.name.equals(anvil) || node.name.equals(signUpdate) || node.name.equals(bookUpdate)) {
            return tellsNames(node, node.name.equals(anvil) ? anvilName : "<init>");
        }
        boolean isPlace = places.contains(node.name) || boxes.contains(node.name);
        boolean takesLetters = node.methods.stream().anyMatch(OwnRewriter::takesLetters);
        if (!isPlace && !isForPlaces(node.name) && !(isBox(node.name) && takesLetters)) {
            return false;
        }
        boolean changed = false;
        boolean givesNames = false;
        for (MethodNode method : node.methods) {
            if (boxes.contains(node.name)) {
                changed |= labels.contains(method.name) && enclose(method, call("box"), () -> call("boxEnds"));
            } else {
                changed |= !method.name.startsWith("<") && draws(method) && enclose(method);
            }
            if (method.desc.equals("()" + Insert.STRING)
                    && (isForPlaces(node.name) || takesLetters && (values.contains(method.name) || VALUES.contains(method.name)))) {
                givesNames |= Insert.returning(method, Kept.class, "typed");
            }
        }
        if (isPlace && !changed) {
            throw new IllegalStateException(node.name + " shows its text in another way");
        }
        return changed || givesNames;
    }

    private boolean tellsBook(ClassNode node) {
        boolean changed = false;
        for (MethodNode method : node.methods.toArray(new MethodNode[0])) {
            if (method.name.equals(save) && method.desc.equals("(Z)V")) {
                changed = Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 0), field(node, pages), new VarInsnNode(Opcodes.ALOAD, 0), field(node, title),
                        Insert.call(Named.class, "give", "(Ljava/lang/Object;" + Insert.STRING + ")V"));
            } else if (method.name.equals(bookDraws) && method.desc.equals("(IIF)V")) {
                List<String> flag = Collections.singletonList(isWritten);
                Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 0), field(node, flag), Insert.call(Drawn.class, "own", "(Z)V"));
                Insert.after(node, method, new VarInsnNode(Opcodes.ALOAD, 0), field(node, flag), Insert.call(Drawn.class, "ownEnds", "(Z)V"));
            }
        }
        if (!changed) {
            throw new IllegalStateException(node.name + " keeps its book in another way");
        }
        return true;
    }

    private static FieldInsnNode field(ClassNode node, List<String> names) {
        for (FieldNode field : node.fields) {
            if (names.contains(field.name)) {
                return new FieldInsnNode(Opcodes.GETFIELD, node.name, field.name, field.desc);
            }
        }
        throw new IllegalStateException(node.name + " has no " + names);
    }

    /** {@code charTyped(char, int)}, and since 1.21.9 with both in one object. */
    private static boolean takesLetters(MethodNode method) {
        return method.desc.startsWith("(C") || method.desc.contains("/CharacterEvent;");
    }

    /** @param by the method that gets the name, the pages of a book, or the lines of a sign, which are one list since 26.3 */
    private static boolean tellsNames(ClassNode node, String by) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            int variable = 1;
            for (Type parameter : Type.getArgumentTypes(method.desc)) {
                // The lines of a sign are components in 1.12.
                String type = parameter.getSort() == Type.ARRAY ? "[Ljava/lang/Object;" : parameter.getDescriptor();
                if (method.name.equals(by) && (GIVEN.contains(type) || parameter.getSort() == Type.ARRAY)) {
                    changed |= Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, variable), Insert.call(Named.class, "give", "(" + type + ")V"));
                }
                variable += parameter.getSize();
            }
        }
        if (!changed) {
            throw new IllegalStateException(node.name + " takes names in another way");
        }
        return true;
    }

    /** {@code visit(consumer, style)}, by which a text gets to the font. */
    private boolean tellsOfMessages(ClassNode node) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (method.desc.endsWith(")Ljava/util/Optional;") && Type.getArgumentTypes(method.desc).length == 2 && !Insert.isStatic(method)) {
                changed |= enclose(method, tell(node), () -> call("saidEnds"));
            }
        }
        if (!changed) {
            throw new IllegalStateException("texts with a key are shown in another way");
        }
        return true;
    }

    private boolean tellsWhoSays(ClassNode node) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (method.name.equals(wrap) && Insert.isStatic(method)) {
                InsnList told = new InsnList();
                told.add(new VarInsnNode(Opcodes.ALOAD, 0));
                told.add(Insert.call(Chat.class, "begins", "(Ljava/lang/Object;)V"));
                changed |= enclose(method, told, () -> call("saidEnds"));
            }
        }
        if (!changed) {
            throw new IllegalStateException("messages become lines in another way");
        }
        return true;
    }

    private InsnList tell(ClassNode node) {
        InsnList told = new InsnList();
        told.add(new VarInsnNode(Opcodes.ALOAD, 0));
        told.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, key, "()" + Insert.STRING, false));
        told.add(Insert.call(Drawn.class, "said", "(" + Insert.STRING + ")V"));
        return told;
    }

    /** What only takes a letter or a press may tell others of it, who show texts of theirs. */
    private boolean draws(MethodNode method) {
        if (fonts.stream().anyMatch(font -> method.desc.contains("L" + font + ";"))) {
            return true;
        }
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) at;
                if (fonts.stream().anyMatch(font -> call.owner.equals(font) || call.desc.contains("L" + font + ";"))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** What {@code method} shows is somebody's own. */
    public static boolean enclose(MethodNode method) {
        return enclose(method, call("own"), () -> call("ownEnds"));
    }

    /** @param last must not need any variable, for the game's code has often dropped its own by then */
    private static boolean enclose(MethodNode method, InsnList first, Supplier<InsnList> last) {
        if (method.instructions.size() == 0) {
            return false;
        }
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at.getOpcode() >= Opcodes.IRETURN && at.getOpcode() <= Opcodes.RETURN) {
                method.instructions.insertBefore(at, last.get());
            }
        }
        method.instructions.insert(first);
        method.maxStack = Math.max(method.maxStack, 1);
        return true;
    }

    private static InsnList call(String method) {
        InsnList called = new InsnList();
        called.add(Insert.call(Drawn.class, method, "()V"));
        return called;
    }
}
