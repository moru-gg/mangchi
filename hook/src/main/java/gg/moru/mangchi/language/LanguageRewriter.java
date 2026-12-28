package gg.moru.mangchi.language;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Lets {@link ChosenLanguage} know of the game's options once they are read, and of a language being chosen. */
public final class LanguageRewriter implements ClassRewriter {
    private final String options = Names.get("options");
    private final String languages = Names.get("languages");
    /** What reads {@code options.txt}. Forge and NeoForge read it twice, by one more method of the same name. */
    private final String load = Names.get("options.load");
    /** Takes the code of a language, or until 1.19.4 what tells of it. */
    private final String select = Names.get("languages.select");

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(options) || type.equals(languages);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        boolean isOptions = node.name.equals(options);
        if (!isOptions && !node.name.equals(languages)) {
            return false;
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (isOptions && method.name.equals(load) && method.desc.endsWith(")V")
                    && (method.access & Opcodes.ACC_STATIC) == 0) {
                // At its end the game has no use for "this" any more, and Java may not have it there either.
                method.instructions.insert(tell(0, "reading", "(Ljava/lang/Object;)V"));
                for (AbstractInsnNode at : method.instructions.toArray()) {
                    if (at.getOpcode() == Opcodes.RETURN) {
                        method.instructions.insertBefore(at, call("read", "()V"));
                    }
                }
                method.maxStack = Math.max(method.maxStack, 1);
                changed = true;
            } else if (!isOptions && method.name.equals(select)) {
                Type chosen = Type.getArgumentTypes(method.desc)[0];
                InsnList tell = tell(1, "chosen", "(Ljava/lang/String;)V");
                if (!chosen.getClassName().equals("java.lang.String")) {
                    tell.insert(tell.getFirst(), new MethodInsnNode(
                            Opcodes.INVOKEVIRTUAL, chosen.getInternalName(), "getCode", "()Ljava/lang/String;", false));
                }
                method.instructions.insert(tell);
                method.maxStack = Math.max(method.maxStack, 1);
                changed = true;
            }
        }
        if (!changed) {
            throw new IllegalStateException("the game keeps its language in another way");
        }
        return true;
    }

    private static InsnList tell(int variable, String what, String desc) {
        InsnList tell = new InsnList();
        tell.add(new VarInsnNode(Opcodes.ALOAD, variable));
        tell.add(call(what, desc));
        return tell;
    }

    private static MethodInsnNode call(String what, String desc) {
        return new MethodInsnNode(
                Opcodes.INVOKESTATIC, Type.getInternalName(ChosenLanguage.class), what, desc, false);
    }
}
