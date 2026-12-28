package gg.moru.mangchi.hook;

import org.objectweb.asm.tree.ClassNode;

/** Changes classes on their way into the game. */
public interface ClassRewriter {
    /**
     * Whether it may want to change a class, told by its internal name and its bytes alone. Asked on Fabric
     * only, for every class; ModLauncher has parsed them all already.
     */
    boolean wants(String type, byte[] bytes);

    /**
     * A class right before it is defined, with everybody's mixins in it. Called from several threads.
     *
     * <p>What it changes has to keep the frames as they are: they are not computed again.
     *
     * @return whether it changed {@code node}
     */
    boolean rewrite(ClassNode node, Origins origins);
}
