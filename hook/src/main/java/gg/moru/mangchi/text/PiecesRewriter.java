package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import java.util.List;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Has {@link Pieces} see each text before the game measures it, cuts it into lines, or puts it into the order it is drawn
 * in. Until 1.12 a text with styles is a string, and {@link Dictionary} knows that.
 */
public final class PiecesRewriter implements ClassRewriter {
    private static final Handle WHOLE = new Handle(Opcodes.H_INVOKESTATIC, Type.getInternalName(Pieces.class), "whole",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);

    private final List<String> places = Names.all("splitter", "client-language");
    private final String text = "L" + Names.get("formatted") + ";";

    private PiecesRewriter() {}

    public static ClassRewriter start(Game game) {
        Pieces.start(game.getLog());
        return new PiecesRewriter();
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return places.contains(type);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!places.contains(node.name)) {
            return false;
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            boolean isAsked = method.desc.startsWith("(" + text) && !Insert.isStatic(method)
                    && (method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_PRIVATE)) == 0;
            changed |= isAsked && Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 1),
                    new InvokeDynamicInsnNode("whole", "(" + text + ")" + text, WHOLE), new VarInsnNode(Opcodes.ASTORE, 1));
        }
        if (!changed) {
            throw new IllegalStateException(node.name + " takes texts in another way");
        }
        return true;
    }
}
