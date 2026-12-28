package gg.moru.mangchi.pack;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import java.util.List;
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
 * Puts {@link BuiltInPack} among the packs the game reads, whenever it reads them. The list of packs a person
 * chose from never sees it, so neither do {@code options.txt} and the screen for it.
 */
public final class PackRewriter implements ClassRewriter {
    private final String reader = Names.get("packs");
    /** Begins {@code createReload}: two executors, what to wait for, and the packs. */
    private static final String PARAMETERS = "(Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;"
            + "Ljava/util/concurrent/CompletableFuture;Ljava/util/List;)";
    private static final int PACKS = 4;

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(reader);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!node.name.equals(reader)) {
            return false;
        }
        for (MethodNode method : node.methods) {
            if (method.desc.startsWith(PARAMETERS) && (method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) == 0) {
                InsnList first = new InsnList();
                first.add(new VarInsnNode(Opcodes.ALOAD, PACKS));
                first.add(new MethodInsnNode(Opcodes.INVOKESTATIC, Type.getInternalName(BuiltInPack.class),
                        "among", "(Ljava/util/List;)Ljava/util/List;", false));
                first.add(new VarInsnNode(Opcodes.ASTORE, PACKS));
                method.instructions.insert(first);
                for (AbstractInsnNode at : method.instructions.toArray()) {
                    if (at.getOpcode() == Opcodes.ARETURN) {
                        method.instructions.insertBefore(at, new InsnNode(Opcodes.DUP));
                        method.instructions.insertBefore(at, new MethodInsnNode(Opcodes.INVOKESTATIC,
                                Type.getInternalName(BuiltInPack.class), "reading", "(Ljava/lang/Object;)V", false));
                    }
                }
                method.maxStack += 1;
                return true;
            }
        }
        throw new IllegalStateException("the game reads its packs in another way");
    }
}
