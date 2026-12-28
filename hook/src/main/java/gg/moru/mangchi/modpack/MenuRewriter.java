package gg.moru.mangchi.modpack;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Origins;
import java.util.HashMap;
import java.util.Map;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Puts {@link MenuTexts} where FancyMenu draws what a layout says. Its editor and its files have the same fields
 * read by other classes, and get what is written there.
 */
public final class MenuRewriter implements ClassRewriter {
    private static final String MOD = "de/keksuccino/fancymenu/customization/";
    /** Has the method that makes a component of every label. */
    private static final String ELEMENT = MOD + "element/AbstractElement";
    /** Picks a line of a file, such as a tip for whoever waits. */
    private static final String BY_CHANCE = MOD + "placeholder/placeholders/other/RandomTextPlaceholder";
    /** Which class draws the text in which field. */
    private static final Map<String, String> FIELDS = new HashMap<>();

    static {
        FIELDS.put(MOD + "element/elements/button/custombutton/ButtonElement", "tooltip");
        FIELDS.put(MOD + "element/elements/text/v2/TextElement", "text");
        FIELDS.put(MOD + "element/elements/tooltip/TooltipElement", "text");
        FIELDS.put(MOD + "layer/ScreenCustomizationLayer", "customMenuTitle");
    }

    private MenuRewriter() {}

    public static ClassRewriter start() {
        MenuTexts.start();
        return new MenuRewriter();
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(ELEMENT) || type.equals(BY_CHANCE) || FIELDS.containsKey(type);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!wants(node.name, null)) {
            return false;
        }
        boolean changed = false;
        String field = FIELDS.get(node.name);
        for (MethodNode method : node.methods) {
            if (field != null) {
                changed |= showField(method, field);
            } else if (method.name.equals("buildComponent")) {
                changed |= Insert.replacing(method, MenuTexts.class, "label");
            } else if (method.name.equals("getReplacementFor")) {
                changed |= Insert.returning(method, MenuTexts.class, "markdown");
            }
        }
        if (!changed) {
            throw new IllegalStateException("FancyMenu shows its texts in another way");
        }
        return true;
    }

    private static boolean showField(MethodNode method, String field) {
        boolean changed = false;
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) at).name.equals(field)
                    && ((FieldInsnNode) at).desc.equals(Insert.STRING)) {
                method.instructions.insert(
                        at, Insert.translate(MenuTexts.class, field.equals("text") ? "markdown" : "label"));
                changed = true;
            }
        }
        return changed;
    }
}
