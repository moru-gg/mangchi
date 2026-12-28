package gg.moru.mangchi.text;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Lets {@link EnglishNames} see each row with its key when the game takes it, and tells it where there is room for two
 * names: everywhere but on a screen, and there in tooltips.
 */
public final class NameRewriter implements ClassRewriter {
    private static final String LIST = "Ljava/util/List;";
    private static final Handle FILL = new Handle(Opcodes.H_INVOKESTATIC, Type.getInternalName(EnglishNames.class), "fill",
            "(Ljava/lang/invoke/MethodHandles$Lookup;" + Insert.STRING
                    + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;)Ljava/lang/invoke/CallSite;", false);
    /** Where a component remembers what {@link EnglishNames#room} said. */
    private static final String ROOM = "mangchi$room";

    private final String translatable = Names.get("translatable");
    private final String component = Names.get("kept-component");
    private final String strings = Names.get("strings");
    private final String screen = Names.get("screen");
    private final String caller = Names.get("screen-caller");
    private final String tooltips = Names.get("tooltips");
    private final String layout = Names.get("layout");
    /** By classes of mods the method that makes a tooltip, or draws one in its own way. */
    private final Map<String, String> ofMods = new HashMap<>();

    public NameRewriter() {
        ofMods.put(Names.get("rei-tooltips"), Names.get("rei-tooltips.draw"));
        ofMods.put(Names.get("emi-fluid"), Names.get("emi-fluid.tooltip"));
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(translatable) || type.equals(component) || type.equals(strings) || type.equals(screen)
                || type.equals(caller) || type.equals(tooltips) || type.equals(layout) || ofMods.containsKey(type);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        boolean changed = false;
        if (node.name.equals(translatable)) {
            changed = name(node);
        } else if (node.name.equals(component)) {
            changed = keep(node);
        } else if (node.name.equals(strings)) {
            changed = give(node);
        } else if (node.name.equals(caller)) {
            changed = call(node);
        }
        if (node.name.equals(screen)) {
            changed = draw(node);
        }
        if (node.name.equals(tooltips)) {
            changed |= tips(node);
        }
        if (node.name.equals(layout)) {
            changed |= lay(node);
        }
        String ofMod = ofMods.get(node.name);
        if (ofMod != null) {
            for (MethodNode method : node.methods) {
                if (method.name.equals(ofMod) && method.instructions.size() > 0) {
                    changed = tip(method);
                }
            }
        }
        return changed;
    }

    /** {@code decomposeTemplate(row, …)}, by which a component with a key takes the row for it apart. */
    private boolean name(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!Insert.isStatic(method) && !method.name.equals("<init>") && method.desc.startsWith("(" + Insert.STRING)
                    && method.desc.endsWith(")V")) {
                for (AbstractInsnNode at : method.instructions.toArray()) {
                    // Forge and NeoForge first look for values as {0}, and go on with a copy of the row.
                    if (at.getOpcode() == Opcodes.INVOKESTATIC && ((MethodInsnNode) at).desc.startsWith("(L" + node.name + ";")
                            && ((MethodInsnNode) at).desc.endsWith("[Ljava/lang/Object;" + Insert.STRING + ")I")) {
                        MethodInsnNode call = (MethodInsnNode) at;
                        Handle loader = new Handle(Opcodes.H_INVOKESTATIC, call.owner, call.name, call.desc, call.itf);
                        method.instructions.set(at, new InvokeDynamicInsnNode("fill", call.desc, FILL, loader));
                    }
                }
                return Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 1), new VarInsnNode(Opcodes.ALOAD, 0),
                        new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, Names.get("translatable.key"), "()" + Insert.STRING, false),
                        row(), new VarInsnNode(Opcodes.ASTORE, 1));
            }
        }
        throw new IllegalStateException("a component takes its row in another way");
    }

    private static MethodInsnNode row() {
        return Insert.call(EnglishNames.class, "row", "(" + Insert.STRING + Insert.STRING + ")" + Insert.STRING);
    }

    /** {@code getVisualOrderText()}, which makes the line anew only where {@code decomposedWith} is another language. */
    private static boolean keep(ClassNode node) {
        String language = "L" + Names.get("language") + ";";
        for (MethodNode method : node.methods) {
            if (!method.desc.equals("()L" + Names.get("char-sequence") + ";")) {
                continue;
            }
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at.getOpcode() != Opcodes.GETFIELD || !((FieldInsnNode) at).desc.equals(language)) {
                    continue;
                }
                String kept = ((FieldInsnNode) at).name;
                node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_TRANSIENT | Opcodes.ACC_SYNTHETIC, ROOM, "I", null, null));
                return Insert.atStart(method,
                        new VarInsnNode(Opcodes.ALOAD, 0),
                        new VarInsnNode(Opcodes.ALOAD, 0),
                        new FieldInsnNode(Opcodes.GETFIELD, node.name, kept, language),
                        new VarInsnNode(Opcodes.ALOAD, 0),
                        new FieldInsnNode(Opcodes.GETFIELD, node.name, ROOM, "I"),
                        Insert.call(EnglishNames.class, "kept", "(Ljava/lang/Object;I)Ljava/lang/Object;"),
                        new TypeInsnNode(Opcodes.CHECKCAST, Names.get("language")),
                        new FieldInsnNode(Opcodes.PUTFIELD, node.name, kept, language),
                        new VarInsnNode(Opcodes.ALOAD, 0),
                        new VarInsnNode(Opcodes.ALOAD, 0),
                        new FieldInsnNode(Opcodes.GETFIELD, node.name, ROOM, "I"),
                        Insert.call(EnglishNames.class, "room", "(I)I"),
                        new FieldInsnNode(Opcodes.PUTFIELD, node.name, ROOM, "I"));
            }
        }
        throw new IllegalStateException("a component keeps nothing of how it is drawn");
    }

    /** {@code I18n.get(key, values)}, for who wants a string and no component. */
    private static boolean give(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(Names.get("strings.get")) && method.desc.startsWith("(" + Insert.STRING) && method.desc.endsWith(")" + Insert.STRING)) {
                Insert.after(node, method, new VarInsnNode(Opcodes.ALOAD, 0), row());
                return true;
            }
        }
        throw new IllegalStateException("nobody gives a text by its key");
    }

    /** What all of a screen is drawn by, with whatever others lay over it. */
    private static boolean draw(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(Names.get("screen.draw")) && method.desc.endsWith("IIF)V")) {
                return Insert.atStart(method, Insert.call(EnglishNames.class, "drawing", "()V"));
            }
        }
        throw new IllegalStateException("this game has no screen.draw");
    }

    /** The same where the game itself, or its loader, calls something that every screen does in its own way. */
    private boolean call(ClassNode node) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at instanceof MethodInsnNode && ((MethodInsnNode) at).desc.endsWith("IIF)V")
                        && (((MethodInsnNode) at).owner.equals(tooltips) || ((MethodInsnNode) at).desc.startsWith("(L" + tooltips + ";"))) {
                    method.instructions.insertBefore(at, Insert.call(EnglishNames.class, "drawing", "()V"));
                    changed = true;
                }
            }
        }
        if (!changed) {
            throw new IllegalStateException("this game draws no screens");
        }
        return true;
    }

    /** A screen that puts its title in the middle measures it in {@code init()}, long before it is drawn. */
    public static boolean lay(ClassNode node) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at.getOpcode() == Opcodes.INVOKEVIRTUAL && ((MethodInsnNode) at).name.equals(Names.get("layout.init"))
                        && ((MethodInsnNode) at).desc.equals("()V")) {
                    method.instructions.insertBefore(at, Insert.call(EnglishNames.class, "laying", "()V"));
                    method.instructions.insert(at, Insert.call(EnglishNames.class, "laid", "()V"));
                    changed = true;
                }
            }
        }
        if (!changed) {
            throw new IllegalStateException(node.name + " is laid out in another way");
        }
        return true;
    }

    /** What takes the lines of a tooltip, and what makes them only to call that. */
    public static boolean tips(ClassNode node) {
        Set<String> takes = new HashSet<>();
        for (MethodNode method : node.methods) {
            if (method.desc.contains(LIST) && method.desc.endsWith(")V") && !method.name.equals("<init>")) {
                takes.add(method.name + method.desc);
            }
        }
        for (MethodNode method : node.methods) {
            if (method.instructions.size() == 0 || !method.desc.endsWith(")V") || !takes.contains(method.name + method.desc) && !calls(method, node.name, takes)) {
                continue;
            }
            tip(method);
        }
        if (takes.isEmpty()) {
            throw new IllegalStateException(node.name + " shows no tooltips");
        }
        return true;
    }

    /** Whatever is made while this goes on is for a tooltip. */
    private static boolean tip(MethodNode method) {
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at.getOpcode() >= Opcodes.IRETURN && at.getOpcode() <= Opcodes.RETURN) {
                method.instructions.insertBefore(at, Insert.call(EnglishNames.class, "tipEnds", "()V"));
            }
        }
        return Insert.atStart(method, Insert.call(EnglishNames.class, "tipBegins", "()V"));
    }

    private static boolean calls(MethodNode method, String owner, Set<String> any) {
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at instanceof MethodInsnNode && ((MethodInsnNode) at).owner.equals(owner)
                    && any.contains(((MethodInsnNode) at).name + ((MethodInsnNode) at).desc)) {
                return true;
            }
        }
        return false;
    }
}
