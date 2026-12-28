package gg.moru.mangchi.screen;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.language.ChosenLanguage;
import gg.moru.mangchi.modpack.Insert;
import gg.moru.mangchi.text.GameLanguage;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Lets {@link Entrance} know of the keys, of the mouse, and of each screen and each frame when all of it is drawn. */
public final class ScreenRewriter implements ClassRewriter {
    private final String keyboard = Names.get("keyboard");
    private final String mouse = Names.get("mouse");
    /** What draws a screen with all that others lay over it. Null where nothing does: then it is done when the game draws its notices. */
    private final String screen = Names.get("screen");
    private final String renderer = Names.get("renderer");
    /** Has these drawn last, whether there is a screen or not. Mods put others in their place. */
    private final String toasts = Names.get("toasts");
    private final String drawToasts = Names.get("toasts.draw");

    private ScreenRewriter() {}

    public static ClassRewriter start(Game game, Supply translations) {
        Entrance.open(game, translations);
        ChosenLanguage.beforeReading(Entrance::options);
        GameLanguage.whenRead(Keys::named);
        return new ScreenRewriter();
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(keyboard) || type.equals(mouse) || type.equals(screen) || type.equals(renderer);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (node.name.equals(keyboard)) {
            InsnList first = new InsnList();
            MethodNode method = find(node, "keyboard.press", "(JIIII)V");
            first.add(new VarInsnNode(Opcodes.ALOAD, 0));
            first.add(new InsnNode(Opcodes.ICONST_0 + Names.kind()));
            first.add(new VarInsnNode(Opcodes.ILOAD, 3));
            first.add(new VarInsnNode(Opcodes.ILOAD, 4));
            first.add(new VarInsnNode(Opcodes.ILOAD, 5));
            first.add(call("key", "(Ljava/lang/Object;IIII)V"));
            method.instructions.insert(first);
            method.maxStack = Math.max(method.maxStack, 5);
            return true;
        }
        if (node.name.equals(mouse)) {
            // A press that is ours comes from another window than the game's, as far as the game can tell.
            InsnList first = new InsnList();
            MethodNode method = find(node, "mouse.press", "(JIII)V");
            first.add(new VarInsnNode(Opcodes.LLOAD, 1));
            first.add(new VarInsnNode(Opcodes.ILOAD, 3));
            first.add(new VarInsnNode(Opcodes.ILOAD, 4));
            first.add(call("mouse", "(JII)J"));
            first.add(new VarInsnNode(Opcodes.LSTORE, 1));
            method.instructions.insert(first);
            method.maxStack = Math.max(method.maxStack, 4);
            return true;
        }
        if (node.name.equals(renderer)) {
            for (MethodNode method : node.methods) {
                for (AbstractInsnNode at : method.instructions.toArray()) {
                    if (at instanceof MethodInsnNode && ((MethodInsnNode) at).owner.equals(toasts)
                            && ((MethodInsnNode) at).name.equals(drawToasts)) {
                        // What it draws with is on the stack.
                        method.instructions.insertBefore(at, new InsnNode(Opcodes.DUP));
                        if (screen == null) {
                            method.instructions.insertBefore(at, new VarInsnNode(Opcodes.ALOAD, 0));
                            method.instructions.insertBefore(at, open(node));
                            method.instructions.insertBefore(at, new InsnNode(Opcodes.ICONST_0 + Names.kind()));
                            method.instructions.insertBefore(at, call("last", "(Ljava/lang/Object;Ljava/lang/Object;I)V"));
                            method.maxStack += 3;
                            return true;
                        }
                        method.instructions.insertBefore(at, call("last", "(Ljava/lang/Object;)V"));
                        method.maxStack++;
                        return true;
                    }
                }
            }
            throw new IllegalStateException("this game draws no notices");
        }
        if (node.name.equals(screen)) {
            // What the game draws a screen by, whatever it is; FancyMenu does all it does inside of it.
            Insert.after(node, find(node, "screen.draw", "IIF)V"),
                    new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 1),
                    new InsnNode(Opcodes.ICONST_0 + Names.kind()),
                    new VarInsnNode(Opcodes.ILOAD, 2), new VarInsnNode(Opcodes.ILOAD, 3), new VarInsnNode(Opcodes.FLOAD, 4),
                    call("drawn", "(Ljava/lang/Object;Ljava/lang/Object;IIIF)V"));
            return true;
        }
        return false;
    }

    /** The screen that is open, from the game itself. */
    private static FieldInsnNode open(ClassNode game) {
        for (FieldNode field : game.fields) {
            if (field.name.equals(Names.get("game.screen"))) {
                return new FieldInsnNode(Opcodes.GETFIELD, game.name, field.name, field.desc);
            }
        }
        throw new IllegalStateException("this game has no game.screen");
    }

    private static MethodNode find(ClassNode node, String place, String descEnd) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(Names.get(place)) && method.desc.endsWith(descEnd)) {
                return method;
            }
        }
        throw new IllegalStateException("this game has no " + place);
    }

    private static MethodInsnNode call(String what, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, Type.getInternalName(Entrance.class), what, desc, false);
    }
}
