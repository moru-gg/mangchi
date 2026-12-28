package gg.moru.mangchi.hook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.modpack.Insert;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Java refuses a class with a mistake in it, and the game does not start without it. */
class RewritingTest {
    /** Puts {@code code} before everything else that the game's {@code said} does. */
    private static ClassRewriter first(AbstractInsnNode... code) {
        return new ClassRewriter() {
            @Override
            public boolean wants(String type, byte[] bytes) {
                return type.equals("game/Sign");
            }

            @Override
            public boolean rewrite(ClassNode node, Origins origins) {
                for (MethodNode method : node.methods) {
                    if (method.name.equals("said")) {
                        return Insert.atStart(method, code);
                    }
                }
                return false;
            }
        };
    }

    private static String said(ClassRewriter... rewriters) {
        StandIn game = new StandIn(Arrays.asList(rewriters), "game");
        game.add("game.Sign", "public static String said(String text) { return text; }");
        return game.run("return Sign.said(\"Hello\");");
    }

    private static final ClassRewriter KOREAN = first(new LdcInsnNode("안녕"), new VarInsnNode(Opcodes.ASTORE, 0));

    @BeforeEach
    void nothingFromBefore() {
        StandIn.warnings();
    }

    @Test
    void whatWouldBreakAClassStaysOutOfIt() {
        assertEquals("안녕", said(KOREAN));
        assertEquals(Collections.emptyList(), StandIn.warnings());

        for (ClassRewriter wrong : new ClassRewriter[] {
            first(new VarInsnNode(Opcodes.ALOAD, 1), new InsnNode(Opcodes.POP)),
            first(new InsnNode(Opcodes.POP)),
            first(new InsnNode(Opcodes.ICONST_1), new VarInsnNode(Opcodes.ASTORE, 0)),
        }) {
            assertEquals("Hello", said(wrong));
            List<String> warnings = StandIn.warnings();
            assertEquals(1, warnings.size());
            assertTrue(warnings.get(0).startsWith("could not change game/Sign"), warnings.get(0));
        }
    }

    @Test
    void theOthersGoOn() {
        ClassRewriter wrong = first(new VarInsnNode(Opcodes.ALOAD, 1), new InsnNode(Opcodes.POP));
        assertEquals("안녕", said(KOREAN, wrong));
        assertEquals("안녕", said(wrong, KOREAN));
        assertEquals(2, StandIn.warnings().size());
    }

    /** The Cave Horror Project has a mod that makes the game's methods anew, without the list of what they catch. */
    @Test
    void aMethodThatAModHasMadeIsNoReasonToStayOut() {
        ClassRewriter mod = new ClassRewriter() {
            @Override
            public boolean wants(String type, byte[] bytes) {
                return false;
            }

            @Override
            public boolean rewrite(ClassNode node, Origins origins) {
                node.methods.forEach(method -> method.tryCatchBlocks = null);
                return true;
            }
        };
        assertEquals("안녕", said(mod, KOREAN));
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    @Test
    void nothingIsLeftOfOneThatGivesUpHalfway() {
        ClassRewriter gives = new ClassRewriter() {
            @Override
            public boolean wants(String type, byte[] bytes) {
                return type.equals("game/Sign");
            }

            @Override
            public boolean rewrite(ClassNode node, Origins origins) {
                KOREAN.rewrite(node, origins);
                throw new IllegalStateException("has nothing else we know");
            }
        };
        assertEquals("Hello", said(gives, first(new InsnNode(Opcodes.NOP))));
        assertEquals(1, StandIn.warnings().size());
    }
}
