package gg.moru.mangchi.modlauncher;

import gg.moru.mangchi.Start;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.GameLog;
import gg.moru.mangchi.hook.Rewriting;
import java.nio.file.Path;
import java.util.function.Predicate;
import org.objectweb.asm.tree.ClassNode;

/** Starts all of ours where the game's classes find it, which is not always where ModLauncher has found us. */
public final class Inside {
    private Inside() {}

    /** @return what has to see each class of the game, and says whether it changed it */
    public static Predicate<ClassNode> start(Path folder) throws ReflectiveOperationException {
        Log log = new GameLog();
        Fml fml = Fml.find();
        Game game = new Game(fml.loader, fml.gameVersion(), folder, log);
        game.setLoaderJar(fml.jar());
        return new Rewriting(Start.with(game), fml.origins(), log)::rewrite;
    }
}
