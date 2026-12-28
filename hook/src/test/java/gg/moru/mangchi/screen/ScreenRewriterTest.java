package gg.moru.mangchi.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.hook.Rewriting;
import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

class ScreenRewriterTest {
    private static final String SCREEN = "net/minecraft/client/gui/screens/Screen";
    /** What draws a screen on Forge before that. */
    private static final String OF_FORGE = "net/minecraftforge/client/ForgeHooksClient";

    /**
     * The game's own class has dropped its variables where the method ends. Mostly nobody sees that, for Fabric's API has
     * Mixin write this class anew; without it Java looks closely.
     */
    private static byte[] drawing(String name, int access, String method, String desc) {
        ClassWriter type = new ClassWriter(0);
        type.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor draw = type.visitMethod(Opcodes.ACC_PUBLIC | access, method, desc, null, null);
        Label end = new Label();
        draw.visitCode();
        draw.visitVarInsn(Opcodes.ILOAD, 2);
        draw.visitJumpInsn(Opcodes.IFEQ, end);
        draw.visitLabel(end);
        draw.visitFrame(Opcodes.F_FULL, 0, new Object[0], 0, new Object[0]);
        draw.visitInsn(Opcodes.RETURN);
        draw.visitMaxs(1, 5);
        draw.visitEnd();
        type.visitEnd();
        return type.toByteArray();
    }

    @Test
    void theGamesOwnScreenIsOneThatJavaTakes() throws ReflectiveOperationException {
        StandIn.likeMojang("1.20.1");
        isTaken(SCREEN, drawing(SCREEN, Opcodes.ACC_FINAL, "renderWithTooltip", "(Ljava/lang/Object;IIF)V"));
    }

    @Test
    void soIsTheOneThatForgeDraws() throws ReflectiveOperationException {
        StandIn.likeForge("1.16.5");
        try {
            isTaken(OF_FORGE, drawing(OF_FORGE, Opcodes.ACC_STATIC, "drawScreen", "(Ljava/lang/Object;Ljava/lang/Object;IIF)V"));
        } finally {
            StandIn.likeMojang("1.20.1");
        }
    }

    private static void isTaken(String name, byte[] before) throws ReflectiveOperationException {
        byte[] after = new Rewriting(Collections.singletonList(ScreenRewriter.start(null, null)), type -> null, StandIn.LOG).rewrite(name, before);
        assertNotSame(before, after);
        Class<?> screen = new ClassLoader(ScreenRewriterTest.class.getClassLoader()) {
            Class<?> define() {
                return defineClass(null, after, 0, after.length);
            }
        }.define();
        // Java verifies a class when somebody asks for its methods.
        assertEquals(1, Arrays.stream(screen.getDeclaredMethods()).filter(method -> !method.isSynthetic()).count());
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }
}
