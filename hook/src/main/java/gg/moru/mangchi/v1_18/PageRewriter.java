package gg.moru.mangchi.v1_18;

import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.BookPages;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Patchouli reads a page by whatever its book lies in: the packs, the game folder, or the jar of its mod, where no
 * pack reaches. There it looks for the player's language and then for English. With this it asks {@link BookPages} first.
 */
final class PageRewriter implements ClassRewriter {
    private static final Handle LOAD = new Handle(Opcodes.H_INVOKESTATIC, Type.getInternalName(BookPages.class), "load",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                    + "Ljava/lang/invoke/MethodHandle;)Ljava/lang/invoke/CallSite;", false);

    private final String builder = Names.get("patchouli-builder");

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(builder);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!node.name.equals(builder)) {
            return false;
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (at.getOpcode() == Opcodes.INVOKEINTERFACE && loads((MethodInsnNode) at)) {
                    MethodInsnNode call = (MethodInsnNode) at;
                    Handle patchouli = new Handle(Opcodes.H_INVOKEINTERFACE, call.owner, call.name, call.desc, true);
                    method.instructions.set(at, new InvokeDynamicInsnNode(
                            "load", "(L" + call.owner + ";" + call.desc.substring(1), LOAD, patchouli));
                    changed = true;
                }
            }
        }
        if (!changed) {
            throw new IllegalStateException("Patchouli reads its pages in another way");
        }
        return true;
    }

    /** {@code loader.loadJson(book, translated, english)} */
    private static boolean loads(MethodInsnNode call) {
        return call.name.equals("loadJson") && call.desc.matches("\\((L[^;]+;){3}\\)Lcom/google/gson/JsonElement;");
    }
}
