package gg.moru.mangchi.typing;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import java.util.HashMap;
import java.util.Map;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Has the text fields tell {@link Known} of the keys that come to them, and ask it what to write and over which letter.
 * They all write in one method, which puts a text in the place of what is between the cursor and the other end of what is
 * selected.
 */
final class FieldRewriter implements ClassRewriter {
    static final String[] FIELDS = {"edit-box", "line-editor", "text-area", "ftblibrary-box", "rei-box"};
    private static final String STRING = Insert.STRING;
    /** Has the lines of its pages in fields that it lets know of a few keys only. Null since those are ordinary ones. */
    private final String book = Names.get("book-editor.pressed") == null ? null : Names.get("book-editor");

    /** Our names for them, by the game's. */
    private final Map<String, String> places = new HashMap<>();

    FieldRewriter() {
        for (String place : FIELDS) {
            if (Names.get(place + ".write") != null) {
                places.put(Names.get(place), place);
            }
        }
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return places.containsKey(type) || type.equals(book);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (node.name.equals(book)) {
            return hears(node, "book-editor");
        }
        String place = places.get(node.name);
        if (place == null) {
            return false;
        }
        // One that is told what is in it has nowhere to look.
        boolean isTold = Names.get(place + ".text") == null;
        MethodNode write = method(node, place + ".write", isTold ? "(" + STRING + STRING + ")V" : "(" + STRING + ")V");
        FieldNode cursor = field(node, place + ".cursor", "I");
        FieldNode mark = field(node, place + ".mark", "I");
        FieldNode text = isTold ? null : field(node, place + ".text", STRING);
        if (write == null || cursor == null || mark == null || text == null && !isTold) {
            // Another version of a mod. The syllable stands beside this one, as with a field that nobody knows.
            return false;
        }
        hears(node, place);

        MethodNode whole = new MethodNode(write.access, write.name, write.desc, write.signature, write.exceptions.toArray(new String[0]));
        write.name = "mangchi$" + write.name;
        write.access = Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC;
        InsnList code = whole.instructions;
        add(code, self(), self());
        if (isTold) {
            add(code, new VarInsnNode(Opcodes.ALOAD, 1));
        } else {
            add(code, self(), get(node, text));
        }
        add(code, self(), get(node, cursor), self(), get(node, mark), call("from", "(Ljava/lang/Object;" + STRING + "II)I"), put(node, mark), self());
        if (isTold) {
            add(code, new VarInsnNode(Opcodes.ALOAD, 1));
        }
        add(code, new VarInsnNode(Opcodes.ALOAD, isTold ? 2 : 1), call("text", "(" + STRING + ")" + STRING),
                new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, write.name, write.desc, false));
        for (FieldNode moved : new FieldNode[] {cursor, mark}) {
            add(code, self(), self());
            if (isTold) {
                add(code, new InsnNode(Opcodes.ACONST_NULL));
            } else {
                add(code, self(), get(node, text));
            }
            add(code, self(), get(node, moved), call(moved == cursor ? "cursor" : "mark", "(Ljava/lang/Object;" + STRING + "I)I"), put(node, moved));
        }
        add(code, new InsnNode(Opcodes.RETURN));
        whole.maxStack = 6;
        whole.maxLocals = isTold ? 3 : 2;
        node.methods.add(whole);
        return true;
    }

    /** Has it say so when a key has come to it, and whether it is waiting for letters. */
    private static boolean hears(ClassNode node, String place) {
        String waiting = Names.get(place + ".waiting");
        FieldNode isWaiting = field(node, place + ".waiting", "Z");
        InsnList code = new InsnList();
        if (waiting == null) {
            // As long as it is there.
            add(code, self(), new InsnNode(Opcodes.ICONST_1));
        } else if (isWaiting != null) {
            add(code, self(), self(), get(node, isWaiting));
        } else if (method(node, place + ".waiting", "()Z") != null) {
            add(code, self(), self(), new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, waiting, "()Z", false));
        } else {
            return false;
        }
        add(code, call("here", "(Ljava/lang/Object;Z)V"));
        String pressed = Names.get(place + ".pressed") == null ? Names.get("listener.pressed") : Names.get(place + ".pressed");
        for (MethodNode method : node.methods) {
            if (method.name.equals(pressed) && method.desc.endsWith(")Z") && !Insert.isStatic(method)) {
                method.instructions.insert(code);
                method.maxStack = Math.max(method.maxStack, 2);
                return true;
            }
        }
        return false;
    }

    private static void add(InsnList code, AbstractInsnNode... more) {
        for (AbstractInsnNode one : more) {
            code.add(one);
        }
    }

    private static VarInsnNode self() {
        return new VarInsnNode(Opcodes.ALOAD, 0);
    }

    private static FieldInsnNode get(ClassNode node, FieldNode field) {
        return new FieldInsnNode(Opcodes.GETFIELD, node.name, field.name, field.desc);
    }

    private static FieldInsnNode put(ClassNode node, FieldNode field) {
        return new FieldInsnNode(Opcodes.PUTFIELD, node.name, field.name, field.desc);
    }

    private static MethodInsnNode call(String what, String desc) {
        return Insert.call(Known.class, what, desc);
    }

    private static MethodNode method(ClassNode node, String place, String desc) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(Names.get(place)) && method.desc.equals(desc)) {
                return method;
            }
        }
        return null;
    }

    private static FieldNode field(ClassNode node, String place, String desc) {
        for (FieldNode field : node.fields) {
            if (field.name.equals(Names.get(place)) && field.desc.equals(desc)) {
                return field;
            }
        }
        return null;
    }
}
