package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import gg.moru.mangchi.text.Drawn;
import gg.moru.mangchi.text.OwnRewriter;
import gg.moru.mangchi.text.TextInCode;
import gg.moru.mangchi.text.Written;
import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The texts mods have in their code, in a game that has them as strings all the way to its font. It puts them together
 * and takes them apart itself in many places, and there they have to stay what they are.
 */
final class OldTexts implements ClassRewriter {
    private static final String STRING = "Ljava/lang/String;";
    private static final String TO_STRING = "(" + STRING + ")" + STRING;
    private static final String BUFFER = "Lio/netty/buffer/ByteBuf;";
    /** What the font's own way to cut a text is called with ours in its place. */
    private static final String INNER = "mangchi$cut";

    private final String font = Names.get("old-font");
    private final String cut = Names.get("old-font.cut");
    private final String chat = Names.get("old-chat");
    private final String says = Names.get("old-chat.says");
    /** Those that make texts out of others. */
    private final List<String> makers = new ArrayList<>();
    private final String probe = Names.get("theoneprobe-values");
    private final String lines = Names.get("old-chat-lines");
    private final String drawLines = Names.get("old-chat-lines.draw");

    OldTexts() {
        for (int i = 1; Names.get("old-maker-" + i) != null; i++) {
            makers.add(Names.get("old-maker-" + i));
        }
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(font) || type.equals(chat) || type.equals(lines) || type.equals(probe) || makers.contains(type);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (node.name.equals(font)) {
            return wrap(node);
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (node.name.equals(chat)) {
                changed |= translate(method);
            } else if (node.name.equals(lines)) {
                // Whatever is not said by somebody was translated when it became lines.
                changed |= method.name.equals(drawLines) && OwnRewriter.enclose(method);
            } else if (node.name.equals(probe)) {
                changed |= send(method);
            } else if (makers.contains(node.name)) {
                changed |= TextInCode.followAll(method);
            }
        }
        return changed;
    }

    /** {@code trimStringToWidth(text, width, isEnd)} cuts what is shown, and gives the mod as much of its own text. */
    private boolean wrap(ClassNode node) {
        for (MethodNode inner : node.methods) {
            if (!inner.name.equals(cut) || !inner.desc.equals("(" + STRING + "IZ)" + STRING)) {
                continue;
            }
            MethodNode outer = new MethodNode(inner.access, inner.name, inner.desc, null, null);
            inner.name = INNER;
            inner.access = Opcodes.ACC_PRIVATE;
            InsnList code = outer.instructions;
            code.add(new VarInsnNode(Opcodes.ALOAD, 1));
            code.add(call(Drawn.class, "text", TO_STRING));
            code.add(new VarInsnNode(Opcodes.ASTORE, 4));
            code.add(new VarInsnNode(Opcodes.ALOAD, 1));
            code.add(new VarInsnNode(Opcodes.ALOAD, 4));
            code.add(new VarInsnNode(Opcodes.ALOAD, 0));
            code.add(new VarInsnNode(Opcodes.ALOAD, 4));
            code.add(new VarInsnNode(Opcodes.ILOAD, 2));
            code.add(new VarInsnNode(Opcodes.ILOAD, 3));
            code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, INNER, inner.desc, false));
            code.add(call(Drawn.class, "fitting", "(" + STRING + STRING + STRING + ")" + STRING));
            code.add(new InsnNode(Opcodes.ARETURN));
            outer.maxStack = 6;
            outer.maxLocals = 5;
            node.methods.add(outer);
            return true;
        }
        throw new IllegalStateException("the font cuts texts in another way");
    }

    /** The chat takes each component apart into lines, with what it says at that moment. */
    private boolean translate(MethodNode method) {
        boolean changed = false;
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at instanceof MethodInsnNode && ((MethodInsnNode) at).name.equals(says)
                    && ((MethodInsnNode) at).desc.equals("()" + STRING)) {
                method.instructions.insert(at, call(Drawn.class, "text", TO_STRING));
                changed = true;
            }
        }
        return changed && tell(method);
    }

    /** What somebody says stays as it is: the first parameter is all of a message, with the key of what is around it. */
    private static boolean tell(MethodNode method) {
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at.getOpcode() == Opcodes.ARETURN) {
                method.instructions.insertBefore(at, call(Drawn.class, "saidEnds", "()V"));
            }
        }
        return Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 0), call(OldChat.class, "begins", "(Ljava/lang/Object;)V"));
    }

    /**
     * The One Probe asks the server what to say about a block, and nothing of ours is left on what comes back: also
     * where both are the same game.
     */
    private static boolean send(MethodNode method) {
        boolean reads = method.desc.equals("(" + BUFFER + ")" + STRING);
        if (!reads && !method.desc.equals("(" + BUFFER + STRING + ")V")) {
            return false;
        }
        if (!reads) {
            InsnList first = new InsnList();
            first.add(new VarInsnNode(Opcodes.ALOAD, 1));
            first.add(call(Written.class, "sent", TO_STRING));
            first.add(new VarInsnNode(Opcodes.ASTORE, 1));
            method.instructions.insert(first);
            method.maxStack = Math.max(method.maxStack, 1);
            return true;
        }
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at.getOpcode() == Opcodes.ARETURN) {
                method.instructions.insertBefore(at, call(Written.class, "read", TO_STRING));
            }
        }
        return true;
    }

    private static MethodInsnNode call(Class<?> owner, String method, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, Type.getInternalName(owner), method, desc, false);
    }
}
