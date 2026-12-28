package gg.moru.mangchi.v1_16;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import gg.moru.mangchi.modpack.ScriptNames;
import gg.moru.mangchi.text.Written;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Finds where the KubeJS of 1.16.5 makes something to show of what a script says: it has a class for its texts, and
 * writes the names a script gives into a language file for the game.
 */
final class ScriptRewriter implements ClassRewriter {
    private final List<String> texts = Names.all("kubejs-text", "kubejs-string");
    private final String pack = Names.get("kubejs-pack");
    private final String component = Names.get("text-component");

    @Override
    public boolean wants(String type, byte[] bytes) {
        return texts.contains(type) || type.equals(pack);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!wants(node.name, null)) {
            return false;
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (!(at instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) at;
                if (call.owner.equals(component) && call.name.equals("<init>") && call.desc.equals("(" + Insert.STRING + ")V")) {
                    method.instructions.insertBefore(at, Insert.translate(Written.class, "shown"));
                    changed = true;
                } else if (node.name.equals(pack) && call.name.equals("addProperty")
                        && call.desc.equals("(" + Insert.STRING + Insert.STRING + ")V")) {
                    method.instructions.insertBefore(at, new InsnNode(Opcodes.DUP2));
                    method.instructions.insertBefore(at, Insert.call(ScriptNames.class, "given", call.desc));
                    method.maxStack += 2;
                    changed = true;
                }
            }
        }
        if (!changed) {
            throw new IllegalStateException("KubeJS makes its texts in another way");
        }
        return true;
    }
}
