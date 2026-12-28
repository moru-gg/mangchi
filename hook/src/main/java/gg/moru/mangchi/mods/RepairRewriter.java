package gg.moru.mangchi.mods;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Small repairs of other mods' screens. Nothing depends on one: it is left out when its class is not as it was,
 * when somebody has turned it off, and when Mod UI Fixes is there, which has repaired the same.
 */
public final class RepairRewriter implements ClassRewriter {
    /** Changes a class it knows, and leaves any other as it is. */
    private interface Repair {
        /** @return whether it knew {@code node} */
        boolean on(ClassNode node);
    }

    private static final class Named {
        final String id;
        final Repair repair;

        Named(String id, Repair repair) {
            this.id = id;
            this.repair = repair;
        }
    }

    private static final Map<String, Named> REPAIRS = new HashMap<>();

    static {
        REPAIRS.put(Repairs.ICONS.replace('.', '/'), new Named("mcjtylib_icons", RepairRewriter::giveRoom));
        REPAIRS.put("mcjty/lib/tooltips/TooltipRender", new Named("mcjtylib_icons", RepairRewriter::saveLines));
        REPAIRS.put("fr/frinn/custommachinery/common/util/Utils",
                new Named("custommachinery_mods", RepairRewriter::nameMods));
        REPAIRS.put("mekanism/client/recipe_viewer/jei/MekJeiWidget",
                new Named("mekanism_gauges", RepairRewriter::passClicks));
    }

    private static final String LIST = "Ljava/util/List;";
    private static final Handle CLICK = new Handle(
            Opcodes.H_INVOKESTATIC, Type.getInternalName(Repairs.class), "click",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                    + "Ljava/lang/invoke/MethodHandle;)Ljava/lang/invoke/CallSite;", false);

    private final Predicate<String> isOn;
    private final Log log;

    public RepairRewriter(Predicate<String> isOn, Log log) {
        this.isOn = isOn;
        this.log = log;
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return REPAIRS.containsKey(type);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        Named named = REPAIRS.get(node.name);
        if (named == null || !isOn.test(named.id) || isRepaired(node)) {
            return false;
        }
        boolean knows = named.repair.on(node);
        if (!knows) {
            log.info(node.name + " is not as it was; " + named.id + " leaves it alone");
        }
        return knows;
    }

    /** By a mixin of Mod UI Fixes. */
    private static boolean isRepaired(ClassNode node) {
        for (MethodNode method : node.methods) {
            List<AnnotationNode> annotations = method.visibleAnnotations;
            for (AnnotationNode annotation : annotations == null ? Collections.<AnnotationNode>emptyList() : annotations) {
                List<Object> values = annotation.values;
                if (annotation.desc.endsWith("/MixinMerged;")
                        && ((String) values.get(values.indexOf("mixin") + 1)).startsWith("moduifixes.")) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * McJtyLib draws the items of a tooltip 20 above their place, over empty lines it has put at the end of the
     * text. Where another mod has a line behind those, the items cover it. In 1.20 it gave them room of their
     * own; here is the same for the versions before and after.
     */
    private static boolean giveRoom(ClassNode node) {
        FieldNode items = field(node, LIST);
        FieldNode perLine = field(node, "I");
        MethodNode height = null;
        MethodNode drawing = null;
        AbstractInsnNode size = null;
        for (MethodNode method : node.methods) {
            if (method.desc.equals("()I") || method.name.equals("getHeight") && method.desc.endsWith(")I")) {
                height = method;
            }
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at instanceof MethodInsnNode && ((MethodInsnNode) at).name.equals("floorDiv")) {
                    drawing = method;
                    size = next(at);
                }
            }
        }
        if (items == null || perLine == null || height == null || size == null) {
            return false;
        }
        // y + Math.floorDiv(i, perLine) * 20 - 20
        AbstractInsnNode times = next(size);
        AbstractInsnNode above = next(next(times));
        if (!isTwenty(size) || times.getOpcode() != Opcodes.IMUL || !isTwenty(above) || next(above).getOpcode() != Opcodes.ISUB) {
            return false;
        }
        drawing.instructions.insertBefore(size, new VarInsnNode(Opcodes.ALOAD, 0));
        drawing.instructions.insertBefore(size, new FieldInsnNode(Opcodes.GETFIELD, node.name, items.name, LIST));
        drawing.instructions.set(size, Insert.call(Repairs.class, "row", "(" + LIST + ")I"));
        drawing.instructions.set(above, new InsnNode(Opcodes.ICONST_0));
        for (AbstractInsnNode at : height.instructions.toArray()) {
            if (at.getOpcode() == Opcodes.IRETURN) {
                for (AbstractInsnNode added : new AbstractInsnNode[] {
                        new InsnNode(Opcodes.POP),
                        new VarInsnNode(Opcodes.ALOAD, 0),
                        new FieldInsnNode(Opcodes.GETFIELD, node.name, items.name, LIST),
                        new VarInsnNode(Opcodes.ALOAD, 0),
                        new FieldInsnNode(Opcodes.GETFIELD, node.name, perLine.name, "I"),
                        Insert.call(Repairs.class, "height", "(" + LIST + "I)I")}) {
                    height.instructions.insertBefore(at, added);
                }
            }
        }
        height.maxStack = Math.max(height.maxStack, 2);
        Repairs.haveRoom = true;
        return true;
    }

    /** With room for the items there are no empty lines. */
    private static boolean saveLines(ClassNode node) {
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (method.name.equals("onMakeTooltip") && at.getOpcode() == Opcodes.INVOKEINTERFACE
                        && ((MethodInsnNode) at).name.equals("isEmpty")) {
                    // if (!items.isEmpty()) { … }
                    method.instructions.insertBefore(at, new VarInsnNode(Opcodes.ALOAD, 0));
                    method.instructions.set(at, Insert.call(
                            Repairs.class, "needNoLines", "(" + LIST + "Ljava/lang/Object;)Z"));
                    method.maxStack++;
                    return true;
                }
            }
        }
        return false;
    }

    /** Custom Machinery lists the blocks of a machine by their names, and more than one mod has a casing. */
    private static boolean nameMods(ClassNode node) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (!method.name.equals("blockIngredientName")) {
                continue;
            }
            MethodInsnNode literal = null;
            MethodInsnNode append = null;
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) at;
                    if (Names.is("component.literal", call.name) && call.desc.startsWith("(" + Insert.STRING + ")")) {
                        literal = call;
                    } else if (call.desc.matches("\\(L[^;]+;\\)L" + call.owner + ";")) {
                        append = call;
                    }
                }
            }
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (literal == null || append == null || !(at instanceof MethodInsnNode)
                        || !((MethodInsnNode) at).owner.endsWith("/PartialBlockState")
                        || !((MethodInsnNode) at).desc.equals("()L" + append.owner + ";")) {
                    continue;
                }
                // block.getName().append(Component.literal(mod))
                method.instructions.insertBefore(at, new InsnNode(Opcodes.DUP));
                AbstractInsnNode last = at;
                for (AbstractInsnNode added : new AbstractInsnNode[] {
                        new InsnNode(Opcodes.SWAP),
                        Insert.call(Repairs.class, "modOf", "(Ljava/lang/Object;)" + Insert.STRING),
                        literal.clone(null), append.clone(null)}) {
                    method.instructions.insert(last, added);
                    last = added;
                }
                changed = true;
            }
            method.maxStack++;
        }
        return changed;
    }

    /** Mekanism's gauges take every click in JEI and do nothing with it, so JEI never gets to open a recipe. */
    private static boolean passClicks(ClassNode node) {
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (method.name.equals("mouseClicked") && at.getOpcode() == Opcodes.INVOKEVIRTUAL
                        && ((MethodInsnNode) at).desc.equals("(DDI)Z")) {
                    MethodInsnNode call = (MethodInsnNode) at;
                    Handle element = new Handle(Opcodes.H_INVOKEVIRTUAL, call.owner, call.name, call.desc, false);
                    method.instructions.set(at, new InvokeDynamicInsnNode(
                            "click", "(L" + call.owner + ";DDI)Z", CLICK, element));
                    return true;
                }
            }
        }
        return false;
    }

    private static FieldNode field(ClassNode node, String desc) {
        for (FieldNode field : node.fields) {
            if (field.desc.equals(desc) && (field.access & Opcodes.ACC_STATIC) == 0) {
                return field;
            }
        }
        return null;
    }

    /** The instruction after this one, without line numbers and the like. */
    private static AbstractInsnNode next(AbstractInsnNode at) {
        AbstractInsnNode next = at.getNext();
        while (next.getOpcode() < 0) {
            next = next.getNext();
        }
        return next;
    }

    private static boolean isTwenty(AbstractInsnNode at) {
        return at.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) at).operand == 20;
    }
}
