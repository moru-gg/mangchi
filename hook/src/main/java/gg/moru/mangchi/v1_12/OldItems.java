package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Lets {@link OldNames} add to what the game says about an item. */
final class OldItems implements ClassRewriter {
    private final String item = Names.get("old-item");
    private final String lines = Names.get("old-item.lines");

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(item);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!node.name.equals(item)) {
            return false;
        }
        for (MethodNode method : node.methods) {
            if (method.name.equals(lines)) {
                Insert.after(node, method, new VarInsnNode(Opcodes.ALOAD, 0),
                        Insert.call(OldNames.class, "below", "(Ljava/util/List;Ljava/lang/Object;)Ljava/util/List;"));
                return true;
            }
        }
        throw new IllegalStateException("the game tells of its items in another way");
    }
}
