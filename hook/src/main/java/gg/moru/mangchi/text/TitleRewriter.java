package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Finds where the game gets what it shows of an advancement: its title, and what it says below that. They are the same for
 * whoever makes one, be it from a data pack or from files that only a mod can read.
 */
public final class TitleRewriter implements ClassRewriter {
    private final String advancement = Names.get("advancement");
    private final List<String> component = Names.all("component", "old-component");

    private TitleRewriter() {}

    public static ClassRewriter start(Game game) {
        Literals.start(game.getLog());
        return new TitleRewriter();
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(advancement);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!node.name.equals(advancement)) {
            return false;
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            int variable = 1;
            for (Type parameter : Type.getArgumentTypes(method.desc)) {
                if (method.name.equals("<init>") && parameter.getSort() == Type.OBJECT && component.contains(parameter.getInternalName())) {
                    changed |= Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, variable),
                            Insert.call(Written.class, "title", "(Ljava/lang/Object;)V"));
                }
                variable += parameter.getSize();
            }
        }
        if (!changed) {
            throw new IllegalStateException("an advancement has its title from somewhere else");
        }
        return true;
    }
}
