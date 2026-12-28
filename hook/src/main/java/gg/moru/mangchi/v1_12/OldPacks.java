package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Puts {@link OldPack} among the packs the game reads. The list a person chooses from never sees it. */
final class OldPacks implements ClassRewriter {
    private final String packs = Names.get("old-packs");
    private final String reload = Names.get("old-packs.reload");

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(packs);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!node.name.equals(packs)) {
            return false;
        }
        for (MethodNode method : node.methods) {
            if (method.name.equals(reload)) {
                return Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 1),
                        Insert.call(OldPack.class, "among", "(Ljava/util/List;)Ljava/util/List;"), new VarInsnNode(Opcodes.ASTORE, 1));
            }
        }
        throw new IllegalStateException("the game reads its packs in another way");
    }
}
