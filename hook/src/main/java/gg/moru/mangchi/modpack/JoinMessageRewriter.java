package gg.moru.mangchi.modpack;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.text.Written;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Finds where First Join Message takes what it says to a player who is new in a world:
 * {@code config/firstjoinmessage.json5}. Others in the same world get it as it is there.
 */
public final class JoinMessageRewriter implements ClassRewriter {
    /** One jar has it for every loader, in {@code firstjoinmessage_common_fabric} and the like. */
    private static final String MOD = "com/natamus/firstjoinmessage";
    private static final String EVENT = "/events/FirstSpawnEvent";
    private static final String REPLACE = "Ljava/lang/CharSequence;Ljava/lang/CharSequence;)" + Insert.STRING;

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.startsWith(MOD) && type.endsWith(EVENT);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!wants(node.name, null)) {
            return false;
        }
        String config = node.name.replace(EVENT, "/config/ConfigHandler");
        boolean changed = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at.getOpcode() == Opcodes.GETSTATIC && ((FieldInsnNode) at).owner.equals(config)
                        && ((FieldInsnNode) at).desc.equals(Insert.STRING)) {
                    method.instructions.insert(at, Insert.translate(Written.class, "shown"));
                    changed = true;
                } else if (at.getOpcode() == Opcodes.INVOKEVIRTUAL && ((MethodInsnNode) at).owner.equals("java/lang/String")
                        && ((MethodInsnNode) at).name.equals("replace") && ((MethodInsnNode) at).desc.equals("(" + REPLACE)) {
                    // The name of the player goes into the translation too.
                    method.instructions.set(at, Insert.call(Written.class, "replace", "(" + Insert.STRING + REPLACE));
                }
            }
        }
        if (!changed) {
            throw new IllegalStateException("First Join Message has its messages somewhere else");
        }
        return true;
    }
}
