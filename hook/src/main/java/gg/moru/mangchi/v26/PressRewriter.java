package gg.moru.mangchi.v26;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import gg.moru.mangchi.screen.Entrance;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Lets {@link Entrance} know of the keys and of the mouse, where the game hands on each press as one object. */
final class PressRewriter implements ClassRewriter {
    private final String keyboard = Names.get("key-events");
    private final String mouse = Names.get("mouse-events");
    /** Whether the left button is 1, and not 0. */
    private final boolean isFromOne = Names.get("sdl-keys") != null;

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(keyboard) || type.equals(mouse);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (node.name.equals(keyboard)) {
            return Insert.atStart(find(node, "key-events.press"),
                    new VarInsnNode(Opcodes.ALOAD, 0), new InsnNode(Opcodes.ICONST_0 + Names.kind()),
                    new VarInsnNode(Opcodes.ALOAD, 4), new VarInsnNode(Opcodes.ALOAD, 4), ask("key-event", "key-event.key"),
                    new VarInsnNode(Opcodes.ILOAD, 3),
                    Insert.call(Entrance.class, "key", "(Ljava/lang/Object;ILjava/lang/Object;II)V"));
        }
        if (node.name.equals(mouse)) {
            // A press that is ours comes from another window than the game's, as far as the game can tell.
            return Insert.atStart(find(node, "mouse-events.press"),
                    new VarInsnNode(Opcodes.LLOAD, 1),
                    new VarInsnNode(Opcodes.ALOAD, 3), ask("mouse-event", "mouse-event.button"),
                    new InsnNode(isFromOne ? Opcodes.ICONST_1 : Opcodes.ICONST_0), new InsnNode(Opcodes.ISUB),
                    new VarInsnNode(Opcodes.ILOAD, 4),
                    Insert.call(Entrance.class, "mouse", "(JII)J"),
                    new VarInsnNode(Opcodes.LSTORE, 1));
        }
        return false;
    }

    private static MethodInsnNode ask(String type, String method) {
        return new MethodInsnNode(Opcodes.INVOKEVIRTUAL, Names.get(type), Names.get(method), "()I", false);
    }

    private static MethodNode find(ClassNode node, String place) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(Names.get(place)) && !Insert.isStatic(method)) {
                return method;
            }
        }
        throw new IllegalStateException("this game has no " + place);
    }
}
