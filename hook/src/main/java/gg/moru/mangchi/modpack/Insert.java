package gg.moru.mangchi.modpack;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * What the rewriters here put into a method. Mods change: a method that is not as it was gets nothing, and what
 * is called in it is ours, so that whatever goes wrong there can be caught.
 */
public final class Insert {
    public static final String STRING = "Ljava/lang/String;";

    private Insert() {}

    public static boolean isStatic(MethodNode method) {
        return (method.access & Opcodes.ACC_STATIC) != 0;
    }

    /** @return true */
    public static boolean atStart(MethodNode method, AbstractInsnNode... instructions) {
        InsnList first = new InsnList();
        for (AbstractInsnNode instruction : instructions) {
            first.add(instruction);
        }
        method.instructions.insert(first);
        method.maxStack = Math.max(method.maxStack, instructions.length);
        return true;
    }

    /**
     * Has a method do {@code more} when it is through, which may use its parameters, and finds on the stack what the
     * method gives back. Nothing can be added at its own end for that: the game's code has often dropped its variables
     * by then, and Java takes no class that asks for them. So what it did goes into a method of another name, and it
     * calls that one.
     */
    public static void after(ClassNode node, MethodNode method, AbstractInsnNode... more) {
        boolean isStatic = isStatic(method);
        MethodNode whole = new MethodNode(method.access, method.name, method.desc, method.signature, method.exceptions.toArray(new String[0]));
        method.name = "mangchi$" + method.name;
        method.access = Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC | method.access & Opcodes.ACC_STATIC;
        int next = 0;
        if (!isStatic) {
            whole.instructions.add(new VarInsnNode(Opcodes.ALOAD, next++));
        }
        for (Type parameter : Type.getArgumentTypes(method.desc)) {
            whole.instructions.add(new VarInsnNode(parameter.getOpcode(Opcodes.ILOAD), next));
            next += parameter.getSize();
        }
        whole.instructions.add(new MethodInsnNode(
                isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, node.name, method.name, method.desc, false));
        for (AbstractInsnNode instruction : more) {
            whole.instructions.add(instruction);
        }
        Type result = Type.getReturnType(method.desc);
        whole.instructions.add(new InsnNode(result.getOpcode(Opcodes.IRETURN)));
        whole.maxStack = Math.max(next, result.getSize() + 2 * more.length);
        whole.maxLocals = next;
        node.methods.add(whole);
    }

    /**
     * Has a static method go on with what {@code type.by} makes of its first parameter, a string.
     *
     * @return false if it has none
     */
    public static boolean replacing(MethodNode method, Class<?> type, String by) {
        return isStatic(method) && method.desc.startsWith("(" + STRING) && atStart(method,
                new VarInsnNode(Opcodes.ALOAD, 0), translate(type, by), new VarInsnNode(Opcodes.ASTORE, 0));
    }

    /**
     * Has a method give back what {@code type.by} makes of its string.
     *
     * @return false if it gives back none
     */
    public static boolean returning(MethodNode method, Class<?> type, String by) {
        boolean changed = false;
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at.getOpcode() == Opcodes.ARETURN && method.desc.endsWith(")" + STRING)) {
                method.instructions.insertBefore(at, translate(type, by));
                changed = true;
            }
        }
        return changed;
    }

    public static MethodInsnNode translate(Class<?> type, String by) {
        return call(type, by, "(" + STRING + ")" + STRING);
    }

    public static MethodInsnNode call(Class<?> type, String method, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, Type.getInternalName(type), method, desc, false);
    }
}
