package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.language.ChosenLanguage;
import gg.moru.mangchi.modpack.Insert;
import gg.moru.mangchi.text.GameLanguage;
import java.util.concurrent.Executor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Has {@link OldRows} read the languages, and lets the game run things between two frames as later ones do. */
final class OldLanguages implements ClassRewriter {
    private final String languages = Names.get("old-languages");
    private final String later = Names.get("game.later");
    private final String game = later == null ? null : Names.get("game");

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(languages) || type.equals(game);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (node.name.equals(game)) {
            MethodNode own = find(node, later);
            MethodNode execute = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, "execute", "(Ljava/lang/Runnable;)V", null, null);
            execute.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            execute.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            execute.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, own.name, own.desc, false));
            execute.instructions.add(new InsnNode(Opcodes.POP));
            execute.instructions.add(new InsnNode(Opcodes.RETURN));
            execute.maxStack = 2;
            execute.maxLocals = 2;
            node.methods.add(execute);
            node.interfaces.add(Type.getInternalName(Executor.class));
            return true;
        }
        if (!node.name.equals(languages)) {
            return false;
        }
        MethodNode reload = find(node, Names.get("old-languages.read"));
        MethodInsnNode read = call(reload, "rows", "rows.read");
        MethodInsnNode give = call(reload, "server-rows", "server-rows.set");
        reload.instructions.set(read, Insert.call(OldRows.class, "load", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/util/List;)V"));
        reload.instructions.set(give, Insert.call(OldRows.class, "tell", "(Ljava/util/Map;)V"));
        Insert.atStart(reload, new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 1), new LdcInsnNode(reload.name),
                Insert.call(GameLanguage.class, "reading", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;)V"));
        return Insert.atStart(find(node, Names.get("old-languages.set")), new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, Names.get("old-language"), Names.get("old-language.code"), "()" + Insert.STRING, false),
                Insert.call(ChosenLanguage.class, "chosen", "(" + Insert.STRING + ")V"));
    }

    private static MethodNode find(ClassNode node, String name) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name)) {
                return method;
            }
        }
        throw new IllegalStateException(node.name + " has no " + name);
    }

    private static MethodInsnNode call(MethodNode method, String type, String place) {
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at instanceof MethodInsnNode && ((MethodInsnNode) at).owner.equals(Names.get(type))
                    && ((MethodInsnNode) at).name.equals(Names.get(place))) {
                return (MethodInsnNode) at;
            }
        }
        throw new IllegalStateException("the game keeps its languages in another way");
    }
}
