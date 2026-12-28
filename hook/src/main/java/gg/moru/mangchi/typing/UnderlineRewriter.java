package gg.moru.mangchi.typing;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.hook.Rewriting;
import gg.moru.mangchi.modpack.Insert;
import java.util.Arrays;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Has what draws the text of a field go by {@link Underline}. */
final class UnderlineRewriter implements ClassRewriter {
    private static final String FORMAT = "java/util/function/BiFunction";
    private static final Type TEXT = Type.getType(String.class);
    /** What is asked with a text and fewer things than these measures it, and does not draw. */
    private static final int LEAST_TO_DRAW = 4;

    private final String box = Names.get("edit-box");
    /** These draw their text as it is: a sign line by line, and one with several lines in parts. */
    private final String sign = Names.get("sign-editor");
    private final String area = Names.get("edit-lines");
    private final String line = Names.get("book-line");
    /** Whether a field with one line does so too. */
    private final boolean isPlain = Names.get("char-sequence") == null;

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(box) || type.equals(sign) || type.equals(area) || type.equals(line);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        boolean isChanged = false;
        if (node.name.equals(sign) || node.name.equals(area) || isPlain && node.name.equals(box)) {
            for (MethodNode method : node.methods) {
                for (AbstractInsnNode at : method.instructions.toArray()) {
                    isChanged |= at instanceof MethodInsnNode && draws(method, (MethodInsnNode) at, node.name.equals(sign) ? "all" : "part");
                }
            }
        } else if (node.name.equals(box)) {
            for (MethodNode method : node.methods.toArray(new MethodNode[0])) {
                if (method.name.equals(Names.get("edit-box.format"))) {
                    format(node, method);
                    return true;
                }
                for (AbstractInsnNode at : method.instructions.toArray()) {
                    if (at instanceof MethodInsnNode && ((MethodInsnNode) at).owner.equals(FORMAT) && !Insert.isStatic(method)) {
                        method.instructions.insertBefore(at, new VarInsnNode(Opcodes.ALOAD, 0));
                        method.instructions.set(at, Insert.call(Underline.class, "formatted",
                                "(L" + FORMAT + ";Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"));
                        method.maxStack++;
                        isChanged = true;
                    }
                }
            }
        } else if (node.name.equals(line)) {
            for (MethodNode method : node.methods) {
                Type[] takes = Type.getArgumentTypes(method.desc);
                if (method.name.equals("<init>") && takes.length > 1 && takes[1].equals(TEXT)) {
                    return Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 2), Insert.translate(Underline.class, "part"), new VarInsnNode(Opcodes.ASTORE, 2));
                }
            }
        }
        return isChanged;
    }

    /** Since 26.1 a field has a method of its own for this. */
    private static void format(ClassNode node, MethodNode method) {
        MethodNode whole = new MethodNode(method.access, method.name, method.desc, null, null);
        method.name = "mangchi$" + method.name;
        AbstractInsnNode[] steps = {
            new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 1), new VarInsnNode(Opcodes.ILOAD, 2),
            Insert.call(Underline.class, "before", "(Ljava/lang/Object;" + TEXT + "I)" + TEXT), new InsnNode(Opcodes.DUP), new VarInsnNode(Opcodes.ASTORE, 3),
            new VarInsnNode(Opcodes.ILOAD, 2), new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, method.name, method.desc, false),
            new VarInsnNode(Opcodes.ALOAD, 1), new VarInsnNode(Opcodes.ALOAD, 3),
            Insert.call(Underline.class, "with", "(Ljava/lang/Object;" + TEXT + TEXT + ")Ljava/lang/Object;"),
            new TypeInsnNode(Opcodes.CHECKCAST, Type.getReturnType(method.desc).getInternalName()), new InsnNode(Opcodes.ARETURN),
        };
        for (AbstractInsnNode step : steps) {
            whole.instructions.add(step);
        }
        whole.maxStack = 4;
        whole.maxLocals = 4;
        node.methods.add(whole);
    }

    /** Lays aside what is on the stack above the text, and puts it back. @return whether it was a call that draws one */
    private static boolean draws(MethodNode method, MethodInsnNode call, String by) {
        Type[] takes = Type.getArgumentTypes(call.desc);
        int text = Arrays.asList(takes).indexOf(TEXT);
        if (text < 0 || takes.length < LEAST_TO_DRAW || call.name.equals("<init>") || Rewriting.isOwn(call.owner)) {
            return false;
        }
        InsnList down = new InsnList();
        InsnList up = new InsnList();
        int next = method.maxLocals;
        for (int i = text + 1; i < takes.length; i++) {
            down.insert(new VarInsnNode(takes[i].getOpcode(Opcodes.ISTORE), next));
            up.add(new VarInsnNode(takes[i].getOpcode(Opcodes.ILOAD), next));
            next += takes[i].getSize();
        }
        method.maxLocals = next;
        down.add(Insert.translate(Underline.class, by));
        method.instructions.insertBefore(call, down);
        method.instructions.insertBefore(call, up);
        return true;
    }
}
