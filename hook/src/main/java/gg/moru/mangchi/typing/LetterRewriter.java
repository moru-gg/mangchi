package gg.moru.mangchi.typing;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Has every key and every letter go by {@link Letters} before the game sees it. */
final class LetterRewriter implements ClassRewriter {
    private final String keyboard = Names.get("keyboard");

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(keyboard);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!node.name.equals(keyboard)) {
            return false;
        }
        MethodNode typed = Rewriters.method(node, "keyboard.typed", "(JII)V");
        MethodNode press = Rewriters.method(node, "keyboard.press", "(JIIII)V");
        Insert.atStart(typed, new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.LLOAD, 1),
                new VarInsnNode(Opcodes.ILOAD, 3), new VarInsnNode(Opcodes.ILOAD, 4),
                Insert.call(Letters.class, "typed", "(Ljava/lang/Object;JII)I"), new VarInsnNode(Opcodes.ISTORE, 3),
                new VarInsnNode(Opcodes.LLOAD, 1), new VarInsnNode(Opcodes.ILOAD, 3),
                Insert.call(Letters.class, "window", "(JI)J"), new VarInsnNode(Opcodes.LSTORE, 1));
        Insert.after(node, typed, Insert.call(Typing.class, "passed", "()V"));
        return Insert.atStart(press, new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.LLOAD, 1),
                new VarInsnNode(Opcodes.ILOAD, 3), new VarInsnNode(Opcodes.ILOAD, 4),
                new VarInsnNode(Opcodes.ILOAD, 5), new VarInsnNode(Opcodes.ILOAD, 6),
                Insert.call(Letters.class, "key", "(Ljava/lang/Object;JIIII)J"), new VarInsnNode(Opcodes.LSTORE, 1));
    }
}
