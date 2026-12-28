package gg.moru.mangchi.modpack;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import java.util.Arrays;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Puts {@link QuestText} into the few places where FTB Quests turns its lines into something to draw. */
public final class QuestRewriter implements ClassRewriter {
    /** Makes a component of a line. Titles, subtitles and descriptions all go through it. */
    private final String texts = Names.get("ftbquests-texts");
    private final String parse = Names.get("ftbquests-texts.parse");
    private final String book = Names.get("ftbquests-book");
    private final String quest = Names.get("ftbquests-quest");
    /** Has lines to show under the mouse until 1.20.1; from 1.21 on it has a title like all else. */
    private final String image = Names.get("ftbquests-image");
    private final String hover = Names.get("ftbquests-image.hover");
    /** Makes JSON of a line for the person who edits it. */
    private final String editor = Names.get("ftbquests-editor");
    /** Makes a name for the files of a title. */
    private final String crate = Names.get("ftbquests-crate");
    private final String table = Names.get("ftbquests-table");
    private final List<String> types = Names.all(
            "ftbquests-texts", "ftbquests-book", "ftbquests-quest", "ftbquests-image", "ftbquests-editor", "ftbquests-crate");

    private static final String LIST = "Ljava/util/List;";
    private static final String OBJECT = "(Ljava/lang/Object;)V";

    QuestRewriter() {}

    public static ClassRewriter start(Game game) {
        QuestText.start(game.getLog());
        return new QuestRewriter();
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return types.contains(type);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!types.contains(node.name)) {
            return false;
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (node.name.equals(texts) && method.name.equals(parse)) {
                changed |= Insert.replacing(method, QuestText.class, "shown");
            } else if (node.name.equals(book) && method.name.equals("refreshGui") && !Insert.isStatic(method)) {
                changed = Insert.atStart(
                        method, new VarInsnNode(Opcodes.ALOAD, 0), Insert.call(QuestText.class, "opened", OBJECT));
            } else if (node.name.equals(quest) && method.name.equals("getDescription")) {
                changed |= showLines(method, "description", "description", "rawDescription", "getRawDescription");
            } else if (node.name.equals(image) && method.name.equals(hover)) {
                changed |= showLines(method, "shown", "hover");
            } else if (node.name.equals(editor) || node.name.equals(crate)) {
                changed |= keepWritten(method);
            }
        }
        if (!changed && (node.name.equals(texts) || node.name.equals(book))) {
            throw new IllegalStateException("FTB Quests shows its lines in another way");
        }
        return changed;
    }

    /** @param from the field or the method that has the lines, which old ones ask for each line */
    private static boolean showLines(MethodNode method, String by, String... from) {
        boolean changed = false;
        for (AbstractInsnNode at : method.instructions.toArray()) {
            boolean isField = at.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) at).desc.equals(LIST)
                    && Arrays.asList(from).contains(((FieldInsnNode) at).name);
            boolean isMethod = at.getOpcode() == Opcodes.INVOKEVIRTUAL && ((MethodInsnNode) at).desc.equals("()" + LIST)
                    && Arrays.asList(from).contains(((MethodInsnNode) at).name);
            if (isField || isMethod) {
                method.instructions.insert(at, Insert.call(QuestText.class, by, "(" + LIST + ")" + LIST));
                changed = true;
            }
        }
        return changed;
    }

    private boolean keepWritten(MethodNode method) {
        boolean changed = false;
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (!(at instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode made = (MethodInsnNode) at;
            InsnList before = new InsnList();
            InsnList after = new InsnList();
            if (made.owner.equals(table) && made.name.equals("getTitle") && made.desc.startsWith("()L")) {
                before.add(new InsnNode(Opcodes.DUP));
                before.add(new InsnNode(Opcodes.DUP));
                after.add(new InsnNode(Opcodes.SWAP));
            } else if (made.owner.equals(texts) && made.desc.startsWith("(" + Insert.STRING)) {
                before.add(new InsnNode(Opcodes.ACONST_NULL));
                after.add(new InsnNode(Opcodes.ACONST_NULL));
            } else {
                continue;
            }
            before.add(Insert.call(QuestText.class, "writing", OBJECT));
            after.add(Insert.call(QuestText.class, "written", OBJECT));
            method.instructions.insertBefore(at, before);
            method.instructions.insert(at, after);
            method.maxStack += 2;
            changed = true;
        }
        return changed;
    }
}
