package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import gg.moru.mangchi.text.EnglishNames;
import gg.moru.mangchi.text.NameRewriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** What {@link NameRewriter} does, until 1.12: there every row is a string, and nothing keeps how it was drawn. */
final class OldNameRewriter implements ClassRewriter {
    private final String drawn = Names.get("rows");
    private final String said = Names.get("server-rows");
    private final String screens = Names.get("screens");
    private final String screen = Names.get("old-screen");
    private final String tooltips = Names.get("old-tooltips");

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(drawn) || type.equals(said) || type.equals(screens) || type.equals(screen) || type.equals(tooltips);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (node.name.equals(drawn)) {
            return name(node, Names.get("rows.one"));
        }
        if (node.name.equals(said)) {
            return name(node, Names.get("server-rows.one"));
        }
        if (node.name.equals(screens)) {
            return Insert.atStart(find(node, Names.get("screens.draw")), Insert.call(EnglishNames.class, "drawing", "()V"));
        }
        if (node.name.equals(screen)) {
            return NameRewriter.tips(node) | NameRewriter.lay(node);
        }
        return node.name.equals(tooltips) && NameRewriter.tips(node);
    }

    private static boolean name(ClassNode node, String one) {
        Insert.after(node, find(node, one), new VarInsnNode(Opcodes.ALOAD, 1),
                Insert.call(EnglishNames.class, "row", "(" + Insert.STRING + Insert.STRING + ")" + Insert.STRING));
        return true;
    }

    private static MethodNode find(ClassNode node, String name) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name)) {
                return method;
            }
        }
        throw new IllegalStateException(node.name + " has no " + name);
    }
}
