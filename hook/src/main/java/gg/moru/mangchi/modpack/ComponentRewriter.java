package gg.moru.mangchi.modpack;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.text.Written;
import java.util.List;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Finds where the game makes a component out of a text it has read: the name of an advancement or an item, a sign,
 * what a function says, and all that a server sends. A chat message is not made there, but where it is shown. A
 * codec has the other way beside it, where a component gives its text to be written out.
 */
public final class ComponentRewriter implements ClassRewriter {
    /** Until 1.20.2 JSON is taken apart by hand, and since then a codec has functions that make each kind. */
    private final List<String> readers = Names.all("component-json", "component-codec", "plain");
    private final String codec = Names.get("component-codec");
    /** A text with a key, whose values the codec writes as they are when they are no components. */
    private final String translatable = Names.get("translatable");
    private final String component = Names.get("component");
    /** Until 1.19 a component is made with a constructor of its own, not with a static method. */
    private final String textComponent = Names.get("text-component");
    /** From 1.19 on, what a component without a key has in it. */
    private final String literal = Names.get("literal");
    private static final String JSON = "(Lcom/google/gson/JsonElement;";
    private static final String TO_JSON = ")Lcom/google/gson/JsonElement;";
    private static final String FUNCTION = "Ljava/util/function/Function;";
    private static final String TO_FUNCTION = "(" + FUNCTION + ")" + FUNCTION;
    private static final String GIVES_TEXT = "()" + Insert.STRING;
    private static final String CHECKED = "(Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;";

    @Override
    public boolean wants(String type, byte[] bytes) {
        return readers.contains(type) || type.equals(translatable);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (node.name.equals(translatable)) {
            return seesValues(node);
        }
        if (!readers.contains(node.name)) {
            return false;
        }
        boolean changed = false;
        boolean asksCodec = false;
        for (MethodNode method : node.methods) {
            boolean isJson = method.desc.startsWith(JSON);
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at instanceof InvokeDynamicInsnNode && makesText((InvokeDynamicInsnNode) at)) {
                    method.instructions.insert(at, Insert.call(Written.class, "reading", TO_FUNCTION));
                    changed = true;
                } else if (at instanceof InvokeDynamicInsnNode && givesText((InvokeDynamicInsnNode) at, node.name)) {
                    method.instructions.insert(at, Insert.call(Written.class, "sending", TO_FUNCTION));
                } else if (at instanceof MethodInsnNode && isJson && makesText((MethodInsnNode) at)) {
                    method.instructions.insertBefore(at, Insert.translate(Written.class, "read"));
                    changed = true;
                } else if (at instanceof MethodInsnNode && !isJson && givesText(method, (MethodInsnNode) at)) {
                    method.instructions.insert(at, Insert.translate(Written.class, "sent"));
                } else if (at instanceof FieldInsnNode && ((FieldInsnNode) at).owner.equals(codec)) {
                    asksCodec |= !node.name.equals(codec);
                }
            }
        }
        if (!changed && !asksCodec) {
            throw new IllegalStateException(node.name + " makes its texts in another way");
        }
        return changed;
    }

    /** Since 1.20.3; before, such a value is read as a component. */
    private static boolean seesValues(ClassNode node) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            changed |= Insert.isStatic(method) && method.desc.equals(CHECKED) && Insert.atStart(method,
                    new VarInsnNode(Opcodes.ALOAD, 0),
                    Insert.call(Written.class, "value", "(Ljava/lang/Object;)Ljava/lang/Object;"),
                    new VarInsnNode(Opcodes.ASTORE, 0));
        }
        return changed;
    }

    /** {@code Component::literal} */
    private static boolean makesText(InvokeDynamicInsnNode call) {
        Handle made = functionOf(call);
        return made != null && made.getTag() == Opcodes.H_INVOKESTATIC
                && made.getDesc().startsWith("(" + Insert.STRING + ")Lnet/minecraft/");
    }

    /** {@code PlainTextContents::text} */
    private static boolean givesText(InvokeDynamicInsnNode call, String owner) {
        Handle made = functionOf(call);
        return made != null && made.getOwner().equals(owner) && made.getDesc().equals(GIVES_TEXT)
                && made.getTag() != Opcodes.H_INVOKESTATIC;
    }

    private static Handle functionOf(InvokeDynamicInsnNode call) {
        return call.desc.equals("()" + FUNCTION) && call.bsmArgs.length > 1 && call.bsmArgs[1] instanceof Handle
                ? (Handle) call.bsmArgs[1] : null;
    }

    /** {@code Component.literal(text)}, or {@code new TextComponent(text)} before 1.19 */
    private boolean makesText(MethodInsnNode call) {
        return call.getOpcode() == Opcodes.INVOKESTATIC && call.desc.startsWith("(" + Insert.STRING + ")Lnet/minecraft/")
                || textComponent != null && call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>")
                        && call.owner.equals(textComponent) && call.desc.equals("(" + Insert.STRING + ")V");
    }

    /**
     * {@code component.tryCollapseToString()}, or a text component's own text before 1.19: either way a text and
     * nothing else is written as a string. In between it is asked for its literal, also by what has just read one.
     */
    private boolean givesText(MethodNode method, MethodInsnNode call) {
        return call.desc.equals(GIVES_TEXT) && (call.owner.equals(component) || call.owner.equals(textComponent)
                || call.owner.equals(literal) && method.desc.endsWith(TO_JSON));
    }
}
