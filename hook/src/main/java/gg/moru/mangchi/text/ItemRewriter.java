package gg.moru.mangchi.text;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Lets {@link EnglishNames} see what the game says about an item. */
public final class ItemRewriter implements ClassRewriter {
    private static final String LIST = "Ljava/util/List;";

    private final String item = Names.get("item");
    private final String lines = Names.get("item.lines");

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
            if (!method.name.equals(lines) || !method.desc.endsWith(")" + LIST)) {
                continue;
            }
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at.getOpcode() == Opcodes.ARETURN) {
                    method.instructions.insertBefore(at, new MethodInsnNode(Opcodes.INVOKESTATIC,
                            Type.getInternalName(EnglishNames.class), "lines", "(" + LIST + ")" + LIST, false));
                }
            }
            return true;
        }
        throw new IllegalStateException("the game tells of its items in another way");
    }
}
