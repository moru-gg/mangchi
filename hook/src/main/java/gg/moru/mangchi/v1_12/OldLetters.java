package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Smooth Font draws a modpack in letters of its own, and takes those it lacks from the computer's "SansSerif". Without
 * Korean in that one there is nothing at all where a translation should be, so it gets another font that has some.
 */
public final class OldLetters implements ClassRewriter {
    private static final String USUAL = "SansSerif";
    /** One letter of each language that has its own. */
    private static final Map<String, Character> LETTERS = new HashMap<>();
    private static volatile Supply translations;

    static {
        LETTERS.put("ko", '\ud55c');
        LETTERS.put("ja", '\u3042');
        LETTERS.put("zh", '\u4e2d');
        LETTERS.put("ru", '\u0416');
        LETTERS.put("uk", '\u0416');
        LETTERS.put("th", '\u0e01');
        LETTERS.put("ar", '\u0639');
        LETTERS.put("he", '\u05d0');
    }

    private final String smoothFont = Names.get("smoothfont-letters");

    private OldLetters() {}

    static ClassRewriter start(Supply translations) {
        OldLetters.translations = translations;
        return new OldLetters();
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return type.equals(smoothFont);
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (!node.name.equals(smoothFont)) {
            return false;
        }
        for (MethodNode method : node.methods) {
            if (method.name.equals("<init>") && method.desc.startsWith("(" + Insert.STRING)) {
                return Insert.atStart(method, new VarInsnNode(Opcodes.ALOAD, 1), Insert.translate(OldLetters.class, "font"),
                        new VarInsnNode(Opcodes.ASTORE, 1));
            }
        }
        throw new IllegalStateException("Smooth Font finds letters in another way");
    }

    /** Called by Smooth Font with the name of a font it is going to use. */
    public static String font(String name) {
        try {
            Character letter = LETTERS.get(translations.getLanguage().split("_")[0]);
            if (!USUAL.equals(name) || letter == null || new Font(name, Font.PLAIN, 1).canDisplay(letter)) {
                return name;
            }
            List<String> others = Arrays.stream(GraphicsEnvironment.getLocalGraphicsEnvironment().getAllFonts())
                    .filter(font -> font.canDisplay(letter)).map(Font::getFamily).distinct().collect(Collectors.toList());
            // Rather one of those that are made for a screen.
            return others.stream().filter(other -> other.contains("Sans") || other.contains("Gothic")).findFirst()
                    .orElse(others.isEmpty() ? name : others.get(0));
        } catch (RuntimeException | Error problem) {
            translations.getLog().warn("no other font for the letters of this language", problem);
            return name;
        }
    }
}
