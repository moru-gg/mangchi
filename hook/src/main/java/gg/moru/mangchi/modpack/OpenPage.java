package gg.moru.mangchi.modpack;

import gg.moru.mangchi.text.Drawn;
import gg.moru.mangchi.text.GameLanguage;
import gg.moru.mangchi.text.Original;
import java.lang.reflect.Constructor;
import java.util.regex.Pattern;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patchouli lays out the lines of a page once, when it is opened. An open one would so stay in its language while the
 * original is shown, and as it was when its texts become others. Here lines remember what they were made of, and those made
 * of the same in the other language are drawn, and clicked at, for as long as that is the one to show.
 */
public final class OpenPage {
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String MADE_OF = "mangchi$madeOf";
    /** {@code new BookTextRenderer(screen, text, x, y, width, lineHeight, color)} */
    private static final Pattern MAKES = Pattern.compile("\\(L[^;]+;L[^;]+;IIIII\\)V");

    private static final class MadeOf {
        final Object[] arguments;
        final int language = language();
        /** The same lines in the language that was shown last, if that is another one; null until somebody wants to see them. */
        Object other;
        int ofOther;

        MadeOf(Object... arguments) {
            this.arguments = arguments;
        }
    }

    private OpenPage() {}

    static boolean rewrite(ClassNode node) {
        MethodInsnNode above = null;
        MethodNode making = null;
        boolean isUsed = false;
        for (MethodNode method : node.methods) {
            isUsed |= isForOthers(method);
            if (method.name.equals("<init>") && MAKES.matcher(method.desc).matches()) {
                making = method;
                above = callAbove(node, method);
            }
        }
        if (above == null || !isUsed) {
            throw new IllegalStateException("Patchouli lays out its pages in another way");
        }
        InsnList remember = new InsnList();
        remember.add(new VarInsnNode(Opcodes.ALOAD, 0));
        remember.add(new VarInsnNode(Opcodes.ALOAD, 1));
        remember.add(new VarInsnNode(Opcodes.ALOAD, 2));
        for (int number = 3; number < 8; number++) {
            remember.add(new VarInsnNode(Opcodes.ILOAD, number));
        }
        remember.add(Insert.call(OpenPage.class, "madeOf", "(" + OBJECT + OBJECT + "IIIII)" + OBJECT));
        remember.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, MADE_OF, OBJECT));
        making.instructions.insert(above, remember);
        making.maxStack = Math.max(making.maxStack, 8);
        node.fields.add(new FieldNode(
                Opcodes.ACC_PRIVATE | Opcodes.ACC_TRANSIENT | Opcodes.ACC_SYNTHETIC, MADE_OF, OBJECT, null, null));
        for (MethodNode method : node.methods) {
            if (isForOthers(method)) {
                // The method goes on with those lines as if it had been called on them.
                Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 0),
                        new FieldInsnNode(Opcodes.GETFIELD, node.name, MADE_OF, OBJECT),
                        Insert.call(OpenPage.class, "shown", "(" + OBJECT + OBJECT + ")" + OBJECT),
                        new TypeInsnNode(Opcodes.CHECKCAST, node.name), new VarInsnNode(Opcodes.ASTORE, 0));
            }
        }
        return true;
    }

    /** Whether a page draws its lines with this, or clicks at them. What that is called is the game's in some versions. */
    private static boolean isForOthers(MethodNode method) {
        return (method.access & Opcodes.ACC_PUBLIC) != 0 && !Insert.isStatic(method) && !method.name.startsWith("<");
    }

    private static MethodInsnNode callAbove(ClassNode node, MethodNode constructor) {
        for (AbstractInsnNode at : constructor.instructions.toArray()) {
            if (at.getOpcode() == Opcodes.INVOKESPECIAL && ((MethodInsnNode) at).owner.equals(node.superName)) {
                return (MethodInsnNode) at;
            }
        }
        return null;
    }

    /** Another number for the original, and each time that the player's language has become another. */
    private static int language() {
        return 2 * Original.times() + (Drawn.isOriginal() ? 1 : 0);
    }

    // Called by Patchouli, on the game's thread.

    /** Lines are laid out. @return what they have to keep */
    public static Object madeOf(Object screen, Object text, int x, int y, int width, int lineHeight, int color) {
        return new MadeOf(screen, text, x, y, width, lineHeight, color);
    }

    /** @return those lines that are in the language to show */
    public static Object shown(Object lines, Object madeOf) {
        MadeOf made = (MadeOf) madeOf;
        int language = language();
        if (made.language == language) {
            return lines;
        }
        if (made.other == null || made.ofOther != language) {
            made.other = again(lines, made.arguments);
            made.ofOther = language;
        }
        return made.other;
    }

    private static Object again(Object lines, Object[] arguments) {
        try {
            for (Constructor<?> constructor : lines.getClass().getConstructors()) {
                if (constructor.getParameterCount() == arguments.length) {
                    return constructor.newInstance(arguments);
                }
            }
            throw new NoSuchMethodException(lines.getClass() + " is made in another way");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError problem) {
            BookPages.stay(problem);
            return lines;
        }
    }

    /** The "th" of a "7th Edition" is of no use in another language. */
    public static String edition(String ordinal) {
        return GameLanguage.text("language.code").startsWith("en") ? ordinal : ordinal.replaceAll("\\D+$", "");
    }
}
