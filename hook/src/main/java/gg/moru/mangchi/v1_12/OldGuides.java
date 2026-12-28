package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.BookPages;
import gg.moru.mangchi.modpack.Insert;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patchouli lays the lines of a page out when it is opened, and has names from its files. An open book would so stay in
 * its language while the original is shown: here it asks for the other text, and lays those lines out once more.
 */
public final class OldGuides implements ClassRewriter {
    private static final String LAY_OUT = "build";
    private static final String TEXT = "text";
    /** Lines that say the original now, with what they said. */
    private static final Map<Object, String> TURNED = new WeakHashMap<>();
    private static volatile Log log;

    private final String lines = Names.get("patchouli-lines");
    private final List<String> named = Arrays.asList(Names.get("patchouli-entry"), Names.get("patchouli-category"));
    private final String screen = Names.get("patchouli-screen");
    private final String edition = Names.get("patchouli-edition");

    private OldGuides() {}

    static ClassRewriter start(Log log) {
        OldGuides.log = log;
        return new OldGuides();
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(lines) || type.equals(screen) || type.equals(edition) || named.contains(type);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!wants(node.name, null)) {
            return false;
        }
        if (node.name.equals(edition)) {
            for (MethodNode method : node.methods) {
                if (method.name.equals("numberToOrdinal")) {
                    before(method, Opcodes.ARETURN, "edition");
                }
            }
            return true;
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (node.name.equals(lines)) {
                changed |= method.name.equals("render")
                        && Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 0), Insert.call(OldGuides.class, "drawn", "(Ljava/lang/Object;)V"));
            } else if (node.name.equals(screen)) {
                changed |= method.name.equals("drawCenteredStringNoShadow") && Insert.atStart(method,
                        new VarInsnNode(Opcodes.ALOAD, 1), Insert.translate(OldGuides.class, "now"), new VarInsnNode(Opcodes.ASTORE, 1));
            } else if ((method.name.equals("getName") || method.name.equals("getDescription")) && method.desc.equals("()" + Insert.STRING)) {
                before(method, Opcodes.ARETURN, "now");
                changed = true;
            }
        }
        if (!changed) {
            throw new IllegalStateException("Patchouli draws its pages in another way");
        }
        return true;
    }

    private static void before(MethodNode method, int opcode, String translation) {
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at.getOpcode() == opcode) {
                method.instructions.insertBefore(at, Insert.translate(OldGuides.class, translation));
            }
        }
    }

    // Called by Patchouli, on the game's thread.

    /** Lines are about to be drawn. */
    public static void drawn(Object lines) {
        String before = TURNED.get(lines);
        boolean isOriginal = OldRows.isOriginal();
        if (isOriginal == (before != null)) {
            return;
        }
        try {
            Field text = lines.getClass().getDeclaredField(TEXT);
            text.setAccessible(true);
            if (isOriginal) {
                before = (String) text.get(lines);
                TURNED.put(lines, before);
                text.set(lines, now(before));
            } else {
                TURNED.remove(lines);
                text.set(lines, before);
            }
            Method layOut = lines.getClass().getDeclaredMethod(LAY_OUT);
            layOut.setAccessible(true);
            layOut.invoke(lines);
        } catch (ReflectiveOperationException | RuntimeException problem) {
            log.warn("a page stays in its language", problem);
        }
    }

    /** The "3rd" of "3rd Edition" is of no use in another language. */
    public static String edition(String ordinal) {
        return OldRows.isEnglish() ? ordinal : ordinal.replaceAll("\\D+$", "");
    }

    /** @return the same in the language that is shown now */
    public static String now(String text) {
        if (text == null || !OldRows.isOriginal()) {
            return text;
        }
        String page = BookPages.english(text);
        return page == null ? OldRows.now(text) : page;
    }
}
