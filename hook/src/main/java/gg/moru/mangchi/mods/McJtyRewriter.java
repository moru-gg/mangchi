package gg.moru.mangchi.mods;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import gg.moru.mangchi.text.Drawn;
import java.util.Arrays;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Puts {@link McJtyText} into McJtyLib, which RFTools, XNet and others make their screens with. What it draws
 * and measures goes through the game's font as it is; here is only what it reads from files, and tooltips. All
 * of this has been the same since 1.12.
 */
public final class McJtyRewriter implements ClassRewriter {
    private static final String GUI = "mcjty/lib/gui/";
    /** Reads the file of a screen, the first of them until 1.12. */
    private static final List<String> READERS = Arrays.asList(GUI + "GuiParserClientTools", GUI + "WindowTools");
    private static final String WINDOW = GUI + "Window";
    /** Somebody types into it. */
    private static final String FIELD = GUI + "widgets/TextField";

    private static final String CONSUMER = "Ljava/util/function/Consumer;";
    private static final String LIST = "Ljava/util/List;";

    private McJtyRewriter() {}

    public static ClassRewriter start(Game game) {
        McJtyText.start(game.getLog());
        return new McJtyRewriter();
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.startsWith(GUI) && (type.equals(WINDOW) || type.equals(FIELD) || READERS.contains(type));
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!wants(node.name, null)) {
            return false;
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (method.name.equals("parseAndHandleClient")) {
                changed |= Insert.isStatic(method) && method.desc.matches("\\(L[^;]+;" + CONSUMER + "\\)V")
                        && Insert.atStart(method,
                                new VarInsnNode(Opcodes.ALOAD, 0), new VarInsnNode(Opcodes.ALOAD, 1),
                                Insert.call(McJtyText.class, "screen",
                                        "(Ljava/lang/Object;" + CONSUMER + ")" + CONSUMER),
                                new VarInsnNode(Opcodes.ASTORE, 1));
            } else if (node.name.equals(WINDOW) && method.desc.equals("()" + LIST) && method.name.equals("getTooltips")) {
                for (AbstractInsnNode at : method.instructions.toArray()) {
                    if (at.getOpcode() == Opcodes.ARETURN) {
                        method.instructions.insertBefore(
                                at, Insert.call(McJtyText.class, "tooltip", "(" + LIST + ")" + LIST));
                        changed = true;
                    }
                }
            } else if (node.name.equals(FIELD) && method.desc.startsWith("(" + Insert.STRING + ")L")
                    && (method.name.equals("text") || method.name.equals("setText"))) {
                changed |= !Insert.isStatic(method) && Insert.atStart(method,
                        new VarInsnNode(Opcodes.ALOAD, 1), Insert.translate(Drawn.class, "edited"),
                        new VarInsnNode(Opcodes.ASTORE, 1));
            }
        }
        if (!changed) {
            throw new IllegalStateException("McJtyLib makes its screens in another way");
        }
        return true;
    }
}
