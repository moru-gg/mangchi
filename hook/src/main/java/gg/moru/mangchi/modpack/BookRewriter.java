package gg.moru.mangchi.modpack;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import java.util.List;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patchouli looks for the pages of a book in the game folder only there. With this it goes on with
 * {@link BookPages} before it falls back to English. And whatever reads guide books when the game reads its
 * packs tells {@link BookPages} of it, so that they can be read again without all the rest. For the original
 * it says which page is the English one, and an open page changes with it: {@link OpenPage}.
 */
public final class BookRewriter implements ClassRewriter {
    private static final Handle FIND = new Handle(Opcodes.H_INVOKESTATIC, Type.getInternalName(BookPages.class), "find",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                    + "Ljava/lang/invoke/MethodHandle;)Ljava/lang/invoke/CallSite;", false);

    private final String folder = Names.get("patchouli-folder");
    private final String pages = Names.get("patchouli-pages");
    private final String lines = Names.get("patchouli-open-lines");
    private final String book = Names.get("patchouli-book");
    /** GuideME was a part of Applied Energistics 2 at first. */
    private final List<String> readers = Names.all("patchouli-packs", "guideme-guide", "ae2-guide");

    private BookRewriter() {}

    public static ClassRewriter start(Game game) {
        BookPages.start(game.getLog());
        return new BookRewriter();
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(folder) || type.equals(pages) || type.equals(lines) || type.equals(book) || readers.contains(type);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (readers.contains(node.name)) {
            return tellsWhatItReads(node);
        }
        if (node.name.equals(pages)) {
            return asksForEnglish(node);
        }
        if (node.name.equals(lines)) {
            return OpenPage.rewrite(node);
        }
        if (node.name.equals(book)) {
            return countsEditions(node);
        }
        if (!node.name.equals(folder)) {
            return false;
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (!method.name.equals("loadJson") || Insert.isStatic(method) || !method.desc.matches("\\(L[^;]+;L[^;]+;\\)L[^;]+;")) {
                continue;
            }
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at.getOpcode() != Opcodes.ACONST_NULL || !isReturned(at)) {
                    continue;
                }
                method.instructions.insertBefore(at, new VarInsnNode(Opcodes.ALOAD, 1));
                method.instructions.insertBefore(at, new VarInsnNode(Opcodes.ALOAD, 2));
                method.instructions.insertBefore(at, Insert.call(BookPages.class, "inPacks",
                        "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"));
                method.instructions.set(at, new TypeInsnNode(
                        Opcodes.CHECKCAST, Type.getReturnType(method.desc).getInternalName()));
                method.maxStack = Math.max(method.maxStack, 2);
                changed = true;
            }
        }
        if (!changed) {
            throw new IllegalStateException("Patchouli loads books in the game folder in another way");
        }
        return true;
    }

    /** The game gives such a one, whatever it is, what it has read, the packs it is from, and a profiler. */
    private static boolean tellsWhatItReads(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (method.desc.matches("\\(Ljava/lang/Object;L[^;]+;L[^;]+;\\)V") && !Insert.isStatic(method)) {
                return Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 2),
                        new VarInsnNode(Opcodes.ALOAD, 3), Insert.call(BookPages.class, "read",
                                "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"));
            }
        }
        return false;
    }

    /**
     * {@code reader.loadJson(book, translated)}, the first call in {@code loadLocalizedJson(book, reader, english)}. The
     * second one, for the English page, is for when there is no other.
     */
    private static boolean asksForEnglish(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!Insert.isStatic(method) || !method.desc.matches("\\((L[^;]+;){3}\\)L[^;]+;")) {
                continue;
            }
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at.getOpcode() == Opcodes.INVOKEINTERFACE && ((MethodInsnNode) at).name.equals("loadJson")) {
                    MethodInsnNode call = (MethodInsnNode) at;
                    Handle patchouli = new Handle(Opcodes.H_INVOKEINTERFACE, call.owner, call.name, call.desc, true);
                    String english = Type.getArgumentTypes(method.desc)[2].getDescriptor();
                    method.instructions.insertBefore(at, new VarInsnNode(Opcodes.ALOAD, 2));
                    method.instructions.set(at, new InvokeDynamicInsnNode(
                            "find", "(L" + call.owner + ";" + call.desc.substring(1).replace(")", english + ")"), FIND, patchouli));
                    method.maxStack++;
                    return true;
                }
            }
        }
        throw new IllegalStateException("Patchouli finds its pages in another way");
    }

    private static boolean countsEditions(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (method.name.equals("numberToOrdinal")) {
                return Insert.returning(method, OpenPage.class, "edition");
            }
        }
        return false;
    }

    private static boolean isReturned(AbstractInsnNode value) {
        AbstractInsnNode next = value.getNext();
        while (next != null && next.getOpcode() < 0) {
            next = next.getNext();
        }
        return next != null && next.getOpcode() == Opcodes.ARETURN;
    }
}
