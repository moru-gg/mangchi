package gg.moru.mangchi.typing;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.core.Switch;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import java.util.Arrays;
import java.util.List;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** What it takes to type Korean, for every version of the game. How it hears of keys differs, and is with each of them. */
public final class Rewriters {
    private static Game game;

    private Rewriters() {}

    public static List<ClassRewriter> all(Game game, Supply translations) {
        Rewriters.game = game;
        Typing.open(game.getLog(), () -> translations.isOn(Switch.TYPING));
        return Arrays.asList(new LetterRewriter(), new FieldRewriter(), new UnderlineRewriter());
    }

    /** @param place what the method is called, by our name for it */
    public static MethodNode method(ClassNode node, String place, String desc) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(Names.get(place)) && method.desc.equals(desc)) {
                return method;
            }
        }
        throw new IllegalStateException("this game has no " + place);
    }

    /** The first screen is there. */
    public static void begin(ClassLoader loader) {
        Typing.begin(game.getLoader(), loader);
    }

    /** Something was turned on or off, or another key was chosen. */
    public static void turn(Supply translations) {
        Typing.choose(translations.getTypingKey());
        Typing.turned();
    }
}
