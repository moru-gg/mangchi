package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import gg.moru.mangchi.modpack.QuestText;
import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Puts {@link QuestText} into the one place where Better Questing turns the lines of a quest into something to draw, and
 * tells {@link OldBook} who is given what comes out.
 */
final class OldQuests implements ClassRewriter {
    private static final String VALUES = "[Ljava/lang/Object;";

    private final String texts = Names.get("betterquesting-texts");
    private final List<String> keepers = Names.all("betterquesting-box", "betterquesting-button");

    private OldQuests() {}

    static ClassRewriter start(Log log) {
        OldBook.start(log);
        return new OldQuests();
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(texts) || keepers.contains(type);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (keepers.contains(node.name)) {
            return remember(node);
        }
        if (!node.name.equals(texts)) {
            return false;
        }
        for (MethodNode method : node.methods) {
            if (method.name.equals(OldBook.TRANSLATE) && method.desc.equals("(" + Insert.STRING + VALUES + ")" + Insert.STRING)) {
                Insert.replacing(method, QuestText.class, "shown");
                Insert.after(node, method, new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 1),
                        Insert.call(OldBook.class, "said", "(" + Insert.STRING + Insert.STRING + VALUES + ")" + Insert.STRING));
                return true;
            }
        }
        throw new IllegalStateException("Better Questing shows its lines in another way");
    }

    private static boolean remember(ClassNode node) {
        boolean isGiven = false;
        boolean isDrawn = false;
        for (MethodNode method : new ArrayList<>(node.methods)) {
            if (method.name.equals("drawPanel") && method.desc.equals("(IIF)V")) {
                isDrawn = Insert.atStart(
                        method, new VarInsnNode(Opcodes.ALOAD, 0), Insert.call(OldBook.class, "drawn", "(Ljava/lang/Object;)V"));
            } else if (method.name.equals(OldBook.SET) || method.name.equals("<init>")) {
                isGiven |= tell(method);
            }
        }
        if (!isGiven || !isDrawn) {
            throw new IllegalStateException("Better Questing keeps its lines in another way");
        }
        return true;
    }

    /** Its end is where a constructor may use what it makes. */
    private static boolean tell(MethodNode method) {
        int text = 1;
        for (Type parameter : Type.getArgumentTypes(method.desc)) {
            if (parameter.getDescriptor().equals(Insert.STRING)) {
                for (AbstractInsnNode at : method.instructions.toArray()) {
                    if (at.getOpcode() == Opcodes.RETURN || at.getOpcode() == Opcodes.ARETURN) {
                        method.instructions.insertBefore(at, new VarInsnNode(Opcodes.ALOAD, 0));
                        method.instructions.insertBefore(at, new VarInsnNode(Opcodes.ALOAD, text));
                        method.instructions.insertBefore(at, Insert.call(OldBook.class, "given", "(Ljava/lang/Object;" + Insert.STRING + ")V"));
                    }
                }
                method.maxStack += 2;
                return true;
            }
            text += parameter.getSize();
        }
        return false;
    }
}
