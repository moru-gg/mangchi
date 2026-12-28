package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.picture.GameTextures;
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

/** Lets {@link GameTextures} choose which file is read. Here a texture opens its file itself, and knows its name. */
final class OldPictures implements ClassRewriter {
    private static final String FILE = "Ljava/io/InputStream;";

    private final String texture = Names.get("old-texture");
    private final String name = Names.get("old-texture.name");

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(texture);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!node.name.equals(texture)) {
            return false;
        }
        for (FieldNode field : node.fields) {
            if (field.name.equals(name) && open(node, field)) {
                return true;
            }
        }
        throw new IllegalStateException(node.name + " loads its pictures in another way");
    }

    private static boolean open(ClassNode node, FieldNode name) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at instanceof MethodInsnNode && ((MethodInsnNode) at).desc.equals("()" + FILE)) {
                    InsnList more = new InsnList();
                    more.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    more.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, name.name, name.desc));
                    more.add(new MethodInsnNode(Opcodes.INVOKESTATIC, Type.getInternalName(GameTextures.class), "open",
                            "(" + FILE + "Ljava/lang/Object;)" + FILE, false));
                    method.instructions.insert(at, more);
                    method.maxStack += 1;
                    changed = true;
                }
            }
        }
        return changed;
    }
}
