package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import gg.moru.mangchi.text.Written;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Finds the places where CraftTweaker makes something to show of what a script says: the lines under an item, and names.
 * The scripts are not looked at, since a string in one may as well be an id.
 */
final class OldScripts implements ClassRewriter {
    private static final String STRING = Insert.STRING;

    private final String text = Names.get("crafttweaker-text");
    private final String row = Names.get("crafttweaker-row");
    private final String name = Names.get("crafttweaker-name");

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(text) || type.equals(row) || type.equals(name);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!wants(node.name, null)) {
            return false;
        }
        for (MethodNode method : node.methods) {
            if (node.name.equals(text) && method.name.equals("<init>") && method.desc.equals("(" + STRING + ")V")) {
                return shown(method, 1);
            }
            // language, key, text
            if (node.name.equals(row) && method.name.equals("<init>") && method.desc.equals("(" + STRING + STRING + STRING + ")V")) {
                return shown(method, 3);
            }
            // set(item, key, name) has the game read a file with this one row, and no mark gets through that.
            if (node.name.equals(name) && Insert.isStatic(method) && method.desc.endsWith(";" + STRING + STRING + ")V")) {
                Insert.after(node, method, new VarInsnNode(Opcodes.ALOAD, 1), new VarInsnNode(Opcodes.ALOAD, 2),
                        Insert.call(OldRows.class, "named", "(" + STRING + STRING + ")V"));
                return true;
            }
        }
        throw new IllegalStateException("scripts make their texts in another way");
    }

    private static boolean shown(MethodNode method, int variable) {
        return Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, variable), Insert.translate(Written.class, "shown"),
                new VarInsnNode(Opcodes.ASTORE, variable));
    }
}
