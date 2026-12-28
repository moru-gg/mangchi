package gg.moru.mangchi.v26;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import gg.moru.mangchi.typing.Rewriters;
import gg.moru.mangchi.typing.Typing;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Has every key and every letter go by {@link EventLetters} before the game sees it. */
final class EventRewriter implements ClassRewriter {
    private final String keyboard = Names.get("key-events");
    /** Null where what the game does when somebody begins to write changes nothing for us. */
    private final String input = Names.get("text-input");

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(keyboard) || type.equals(input);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (node.name.equals(input)) {
            Insert.after(node, Rewriters.method(node, "text-input.start", "(Ljava/lang/Object;)V"), Insert.call(Typing.class, "started", "()V"));
            return true;
        }
        if (!node.name.equals(keyboard)) {
            return false;
        }
        String letter = Names.get("letter-event");
        MethodNode typed = Rewriters.method(node, "key-events.typed", "(JL" + letter + ";)V");
        MethodNode press = Rewriters.method(node, "key-events.press", "(JIL" + Names.get("key-event") + ";)V");
        Insert.atStart(typed, new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.LLOAD, 1), new VarInsnNode(Opcodes.ALOAD, 3),
                new VarInsnNode(Opcodes.ALOAD, 3), ask("letter-event", "letter-event.code"),
                Insert.call(EventLetters.class, "typed", "(Ljava/lang/Object;JLjava/lang/Object;I)Ljava/lang/Object;"),
                new TypeInsnNode(Opcodes.CHECKCAST, letter), new VarInsnNode(Opcodes.ASTORE, 3),
                new VarInsnNode(Opcodes.LLOAD, 1), Insert.call(EventLetters.class, "window", "(J)J"), new VarInsnNode(Opcodes.LSTORE, 1));
        Insert.after(node, typed, Insert.call(Typing.class, "passed", "()V"));
        // SDL has no other number for a key than its place.
        AbstractInsnNode[] scan = Names.get("key-event.scan") == null ? new AbstractInsnNode[] {new InsnNode(Opcodes.ICONST_0), new InsnNode(Opcodes.NOP)}
                : new AbstractInsnNode[] {new VarInsnNode(Opcodes.ALOAD, 4), ask("key-event", "key-event.scan")};
        return Insert.atStart(press, new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.LLOAD, 1),
                new VarInsnNode(Opcodes.ALOAD, 4), ask("key-event", "key-event.key"), scan[0], scan[1],
                new VarInsnNode(Opcodes.ILOAD, 3), new VarInsnNode(Opcodes.ALOAD, 4), ask("key-event", "key-event.others"),
                Insert.call(EventLetters.class, "key", "(Ljava/lang/Object;JIIII)J"), new VarInsnNode(Opcodes.LSTORE, 1));
    }

    private static MethodInsnNode ask(String type, String method) {
        return new MethodInsnNode(Opcodes.INVOKEVIRTUAL, Names.get(type), Names.get(method), "()I", false);
    }
}
