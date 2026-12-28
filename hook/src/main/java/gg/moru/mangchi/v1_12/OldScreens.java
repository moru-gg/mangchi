package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import gg.moru.mangchi.screen.Entrance;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Lets {@link OldInput} know of keys, of presses and of screens, {@link OldTyping} of letters, and {@link Entrance} of the end of a frame. */
final class OldScreens implements ClassRewriter {
    private static final String KEYBOARD = "org/lwjgl/input/Keyboard";
    private static final String MOUSE = "org/lwjgl/input/Mouse";
    /** Asks the mods what to show instead of a screen. */
    private static final String OPENING = "net/minecraftforge/client/event/GuiOpenEvent";

    private final String screen = Names.get("old-screen");
    private final String screens = Names.get("screens");
    private final String toasts = Names.get("old-toasts");
    private final String game = screen == null ? null : Names.get("game");
    private final String box = screen == null ? null : Names.get("edit-box");

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(game) || type.equals(screen) || type.equals(screens) || type.equals(box);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (node.name.equals(screens)) {
            for (MethodNode method : node.methods) {
                if (method.name.equals(Names.get("screens.draw"))) {
                    Insert.after(node, method, new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ILOAD, 1),
                            new VarInsnNode(Opcodes.ILOAD, 2), new VarInsnNode(Opcodes.FLOAD, 3),
                            Insert.call(OldInput.class, "drawn", "(Ljava/lang/Object;IIF)V"));
                    return true;
                }
            }
            throw new IllegalStateException("Forge draws screens in another way");
        }
        if (node.name.equals(box)) {
            for (MethodNode method : node.methods) {
                if (method.name.equals(Names.get("edit-box.draw"))) {
                    return Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 0), Insert.call(OldTyping.class, "drawn", "(Ljava/lang/Object;)V"));
                }
            }
            throw new IllegalStateException("a field is not drawn");
        }
        boolean changed = false;
        if (node.name.equals(game) || node.name.equals(screen)) {
            for (MethodNode method : node.methods) {
                for (AbstractInsnNode at : method.instructions.toArray()) {
                    if (at instanceof MethodInsnNode) {
                        changed |= look(method, (MethodInsnNode) at);
                    }
                }
            }
            if (!changed) {
                throw new IllegalStateException(node.name + " asks for no keys");
            }
        }
        return changed;
    }

    private boolean look(MethodNode method, MethodInsnNode call) {
        InsnList more = new InsnList();
        if (call.owner.equals(KEYBOARD) && call.name.equals("next")) {
            call.owner = Type.getInternalName(OldTyping.class);
            more.add(new MethodInsnNode(Opcodes.INVOKESTATIC, KEYBOARD, "getEventKey", "()I", false));
            more.add(new MethodInsnNode(Opcodes.INVOKESTATIC, KEYBOARD, "getEventKeyState", "()Z", false));
            more.add(Insert.call(OldInput.class, "key", "(ZIZ)Z"));
        } else if (call.owner.equals(MOUSE) && call.name.equals("next")) {
            call.owner = Type.getInternalName(OldTyping.class);
            call.name = "nextOfMouse";
            more.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MOUSE, "getEventButton", "()I", false));
            more.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MOUSE, "getEventButtonState", "()Z", false));
            more.add(Insert.call(OldInput.class, "mouse", "(ZIZ)Z"));
        } else if (call.owner.equals(OPENING) && call.name.equals("getGui")) {
            more.add(new InsnNode(Opcodes.DUP));
            more.add(new VarInsnNode(Opcodes.ALOAD, 1));
            more.add(new InsnNode(Opcodes.SWAP));
            more.add(Insert.call(OldInput.class, "opens", "(Ljava/lang/Object;Ljava/lang/Object;)V"));
        } else if (call.owner.equals(toasts) && call.name.equals(Names.get("old-toasts.draw"))) {
            // These come last in a frame, whether there is a screen or not.
            method.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, 0));
            method.instructions.insertBefore(call, Insert.call(Entrance.class, "last", "(Ljava/lang/Object;)V"));
            method.maxStack++;
            return true;
        } else {
            return false;
        }
        method.instructions.insert(call, more);
        method.maxStack += 2;
        return true;
    }
}
