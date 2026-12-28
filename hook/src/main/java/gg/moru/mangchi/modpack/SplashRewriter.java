package gg.moru.mangchi.modpack;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.text.Written;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Finds where the game reads the yellow lines on its title, of which many modpacks bring their own. */
public final class SplashRewriter implements ClassRewriter {
    private final String reader = Names.get("splashes");
    private static final String LINES = "()Ljava/util/stream/Stream;";

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(reader);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!node.name.equals(reader)) {
            return false;
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at instanceof MethodInsnNode && ((MethodInsnNode) at).owner.equals("java/io/BufferedReader")
                        && ((MethodInsnNode) at).name.equals("lines") && ((MethodInsnNode) at).desc.equals(LINES)) {
                    method.instructions.insert(at, Insert.call(Written.class, "lines", "(Ljava/util/stream/Stream;)Ljava/util/stream/Stream;"));
                    changed = true;
                }
            }
        }
        if (!changed) {
            throw new IllegalStateException("The game reads the lines for its title in another way");
        }
        return true;
    }
}
