package gg.moru.mangchi.v1_16;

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
 * Patchouli looks for a page in another language only where the English one is, in the jar of its mod or in the game
 * folder, and in no resource pack. With this it asks {@link BookPages} first.
 */
final class PageRewriter implements ClassRewriter {
    private static final Handle OPEN = new Handle(Opcodes.H_INVOKESTATIC, Type.getInternalName(BookPages.class), "open",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                    + "Ljava/lang/invoke/MethodHandle;)Ljava/lang/invoke/CallSite;", false);

    private final String contents = Names.get("patchouli-contents");

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(contents);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!node.name.equals(contents)) {
            return false;
        }
        boolean changed = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                // In itself it calls itself, for the English one.
                if (at.getOpcode() == Opcodes.INVOKEVIRTUAL && !method.name.equals("loadJson") && opens((MethodInsnNode) at)) {
                    MethodInsnNode call = (MethodInsnNode) at;
                    Handle patchouli = new Handle(Opcodes.H_INVOKEVIRTUAL, call.owner, call.name, call.desc, false);
                    method.instructions.set(at, new InvokeDynamicInsnNode(
                            "open", "(L" + call.owner + ";" + call.desc.substring(1), OPEN, patchouli));
                    changed = true;
                }
            }
        }
        if (!changed) {
            throw new IllegalStateException("Patchouli opens its pages in another way");
        }
        return true;
    }

    /** {@code loadJson(translated, english)} */
    private static boolean opens(MethodInsnNode call) {
        return call.name.equals("loadJson") && call.desc.matches("\\(L[^;]+;L[^;]+;\\)Ljava/io/InputStream;");
    }
}
