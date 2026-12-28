package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Finds where the game gets what somebody may have called something, and tells {@link Kept}: packets, the world, an animal. */
public final class KeptRewriter implements ClassRewriter {
    private static final String ANY = "(Ljava/lang/Object;)V";

    private final List<String> places = Names.all("nbt", "packet", "advancements", "entity", "item", "old-item", "sign-text", "sign-block", "ftblibrary-snbt");

    private KeptRewriter() {}

    public static ClassRewriter start(Log log) {
        Kept.start(log);
        return new KeptRewriter();
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return places.contains(type);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!places.contains(node.name)) {
            return false;
        }
        boolean changed = false;
        for (MethodNode method : node.methods.toArray(new MethodNode[0])) {
            changed |= method.instructions.size() > 0 && tell(node, method);
        }
        if (!changed) {
            throw new IllegalStateException(node.name + " has the names in it in another way");
        }
        return true;
    }

    private static boolean tell(ClassNode node, MethodNode method) {
        if (isIt("nbt", "nbt.read", node, method)) {
            // readNamedTagData(type, key, input, …)
            Insert.after(node, method, new InsnNode(Opcodes.DUP), new VarInsnNode(Opcodes.ALOAD, 1), new InsnNode(Opcodes.SWAP),
                    Insert.call(Kept.class, "read", "(" + Insert.STRING + "Ljava/lang/Object;)V"));
            return true;
        }
        if (isIt("ftblibrary-snbt", null, node, method)) {
            return putsNames(method);
        }
        if (isIt("packet", "packet.read", node, method) && method.desc.endsWith("I)" + Insert.STRING)) {
            return Insert.returning(method, Kept.class, "received");
        }
        if (isIt("packet", "packet.write", node, method) && !isShort(node, method)) {
            // The first parameter, or the one behind the packet.
            return Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 1), Insert.call(Kept.class, "sent", "(Ljava/lang/CharSequence;)V"));
        }
        if (isIt("advancements", "advancements.read", node, method) && method.desc.startsWith("(L")) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at.getOpcode() == Opcodes.RETURN) {
                    method.instructions.insertBefore(at, Insert.call(Kept.class, "advancementsEnd", "()V"));
                }
            }
            return Insert.atStart(method, Insert.call(Kept.class, "advancements", "()V"));
        }
        if (isIt("entity", "entity.called", node, method) && method.desc.startsWith("()L")) {
            Insert.after(node, method, new InsnNode(Opcodes.DUP), new VarInsnNode(Opcodes.ALOAD, 0),
                    Insert.call(Kept.class, "entity", "(Ljava/lang/Object;Ljava/lang/Object;)V"));
            return true;
        }
        if (isIt("item", "item.name", node, method) || isIt("old-item", "old-item.name", node, method)) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at.getOpcode() == Opcodes.ARETURN) {
                    method.instructions.insertBefore(at, new InsnNode(Opcodes.DUP));
                    method.instructions.insertBefore(at, Insert.call(Kept.class, "item", ANY));
                    method.maxStack++;
                }
            }
            return true;
        }
        if (isIt("sign-text", "sign-text.new", node, method)) {
            String lines = Type.getArgumentTypes(method.desc).length > 1 ? Type.getArgumentTypes(method.desc)[0].getDescriptor() : "";
            return !lines.isEmpty() && Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 1), sign(lines));
        }
        if (isIt("sign-block", "sign-block.load", node, method)) {
            for (FieldNode field : node.fields) {
                if (field.name.equals(Names.get("sign-block.lines"))) {
                    Insert.after(node, method, new VarInsnNode(Opcodes.ALOAD, 0),
                            new FieldInsnNode(Opcodes.GETFIELD, node.name, field.name, field.desc), sign(field.desc));
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether another one with the same name takes more, which this one only calls. */
    private static boolean isShort(ClassNode node, MethodNode method) {
        return node.methods.stream().anyMatch(other -> other.name.equals(method.name) && other.desc.length() > method.desc.length());
    }

    private static MethodInsnNode sign(String lines) {
        return Insert.call(Kept.class, "sign", "(" + (lines.startsWith("[") ? "[Ljava/lang/Object;" : lines) + ")V");
    }

    /** {@code map.put(key, value)}, where FTB Library reads a file that is written like what the game has in the world. */
    private static boolean putsNames(MethodNode method) {
        boolean changed = false;
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at instanceof MethodInsnNode && ((MethodInsnNode) at).desc.startsWith("(" + Insert.STRING + "L" + Names.get("nbt-any") + ";)")) {
                method.instructions.insertBefore(at, new InsnNode(Opcodes.DUP2));
                method.instructions.insertBefore(at, Insert.call(Kept.class, "read", "(" + Insert.STRING + "Ljava/lang/Object;)V"));
                method.maxStack += 2;
                changed = true;
            }
        }
        return changed;
    }

    private static boolean isIt(String type, String member, ClassNode node, MethodNode method) {
        return node.name.equals(Names.get(type)) && (member == null || method.name.equals(Names.get(member)));
    }
}
