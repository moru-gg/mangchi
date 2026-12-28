package gg.moru.mangchi.picture;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Lets {@link GameTextures} choose which file is read wherever a picture is loaded that may have words in it. The
 * game does it in one place for screens, quests and books; blocks and items come another way. FancyMenu and
 * GuideME have one of their own.
 */
public final class TextureRewriter implements ClassRewriter {
    private final String ofGame = Names.get("texture-file");
    /** FancyMenu had one for all kinds of pictures until 3.9. */
    private final List<String> ofMenus = Names.all("fancymenu-picture", "fancymenu-old-picture");
    /** GuideME was a part of Applied Energistics 2 at first. */
    private final List<String> ofGuides = Names.all("guideme-picture", "ae2-guide-picture");

    private static final String FILE = "Ljava/io/InputStream;";
    private static final String STRING = "Ljava/lang/String;";
    private static final String OBJECT = "Ljava/lang/Object;";

    private TextureRewriter() {}

    public static ClassRewriter start(Game game, Supply translations) {
        GameTextures.start(translations, game.getFolder());
        return new TextureRewriter();
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(ofGame) || ofMenus.contains(type) || ofGuides.contains(type);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        boolean isOfGame = node.name.equals(ofGame);
        if (!isOfGame && !ofMenus.contains(node.name) && !ofGuides.contains(node.name)) {
            return false;
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if ((method.access & Opcodes.ACC_STATIC) == 0) {
                continue;
            }
            if (isOfGame) {
                changed |= ofGame(method);
            } else if (method.name.equals("populateTexture") && method.desc.equals("(L" + node.name + ";" + FILE + STRING + ")V")) {
                begin(method, new int[] {1, 2, 0}, "openOfMenu", "(" + FILE + STRING + OBJECT + ")" + FILE);
                changed = true;
            } else if (method.name.equals("load") && method.desc.endsWith(";[B)L" + node.name + ";")) {
                begin(method, new int[] {1}, "ofGuide", "([B)[B");
                changed = true;
            }
        }
        if (!changed) {
            throw new IllegalStateException(node.name + " loads its pictures in another way");
        }
        return true;
    }

    /** {@code load(ResourceManager, ResourceLocation)}, right after it has opened the file. */
    private static boolean ofGame(MethodNode method) {
        boolean changed = false;
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at instanceof MethodInsnNode && ((MethodInsnNode) at).desc.equals("()" + FILE)
                    && Type.getArgumentTypes(method.desc).length == 2) {
                InsnList more = new InsnList();
                more.add(new VarInsnNode(Opcodes.ALOAD, 1));
                more.add(call("open", "(" + FILE + OBJECT + ")" + FILE));
                method.instructions.insert(at, more);
                method.maxStack += 1;
                changed = true;
            }
        }
        return changed;
    }

    /** Has a method begin with another one of its arguments. @param variables what decides it; the first is that one */
    private static void begin(MethodNode method, int[] variables, String what, String desc) {
        InsnList first = new InsnList();
        for (int variable : variables) {
            first.add(new VarInsnNode(Opcodes.ALOAD, variable));
        }
        first.add(call(what, desc));
        first.add(new VarInsnNode(Opcodes.ASTORE, variables[0]));
        method.instructions.insert(first);
        method.maxStack = Math.max(method.maxStack, variables.length);
    }

    private static MethodInsnNode call(String what, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, Type.getInternalName(GameTextures.class), what, desc, false);
    }
}
