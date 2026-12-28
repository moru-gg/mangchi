package gg.moru.mangchi.modpack;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.text.GameLanguage;
import gg.moru.mangchi.text.Written;
import java.util.Arrays;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Finds the few places where KubeJS makes something to show of what a script says, and KubeGroovy, which is made after
 * it. The scripts are not looked at: a string in one may as well be an id, or a letter in a recipe.
 */
public final class ScriptRewriter implements ClassRewriter {
    /** One of these makes every component of a plain string. */
    private static final List<String> MAKERS = Arrays.asList("ofString", "string", "literal");
    private static final String THREE = "(" + Insert.STRING + Insert.STRING + Insert.STRING + ")V";

    private final List<String> texts = Names.all("kubejs-texts", "kubegroovy-texts");
    private final List<String> names = Names.all("kubejs-names", "kubegroovy-names");

    private ScriptRewriter() {}

    public static ClassRewriter start() {
        GameLanguage.whenRead(ScriptNames::translated);
        return new ScriptRewriter();
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return texts.contains(type) || names.contains(type);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!wants(node.name, null)) {
            return false;
        }
        boolean isText = texts.contains(node.name);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (isText && MAKERS.contains(method.name)) {
                changed |= Insert.replacing(method, Written.class, "shown");
            } else if (!isText && method.name.equals("add") && method.desc.equals(THREE) && !Insert.isStatic(method)
                    && node.fields.stream().anyMatch(field -> field.name.equals("lang") && field.desc.equals(Insert.STRING))) {
                // add(namespace, key, name)
                changed = Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 0),
                        new FieldInsnNode(Opcodes.GETFIELD, node.name, "lang", Insert.STRING),
                        new VarInsnNode(Opcodes.ALOAD, 2), new VarInsnNode(Opcodes.ALOAD, 3),
                        Insert.call(ScriptNames.class, "given", THREE));
            }
        }
        if (!changed) {
            throw new IllegalStateException("scripts make their texts in another way");
        }
        return true;
    }
}
