package gg.moru.mangchi.launchwrapper;

import gg.moru.mangchi.hook.Rewriting;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import javax.annotation.Resource;
import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.LaunchClassLoader;

/**
 * Sees each class after Mixin. LaunchWrapper asks everybody in the order they came in, and Mixin comes in once more
 * with each step of the start. So we are at the end of a list that others only add to before us.
 *
 * <p>The annotation is a sign for Mixin, which runs what has none over classes it only wants to look at.
 */
@Resource
final class LastTransformer implements IClassTransformer {
    private final Rewriting rewriting;

    private LastTransformer(Rewriting rewriting) {
        this.rewriting = rewriting;
    }

    static void show(Rewriting rewriting, LaunchClassLoader loader) throws ReflectiveOperationException {
        Field place = LaunchClassLoader.class.getDeclaredField("transformers");
        place.setAccessible(true);
        place.set(loader, new Line(loader.getTransformers(), new LastTransformer(rewriting)));
    }

    /** @param name what the class is called in its file; {@code shown} is what it is called while the game runs */
    @Override
    public byte[] transform(String name, String shown, byte[] type) {
        return rewriting.rewrite(shown.replace('.', '/'), type);
    }

    /**
     * Whoever goes through it comes to us last. It says of nobody but the others that they are in it: Forge puts one in
     * and then takes the last there is for its own.
     */
    static final class Line extends ArrayList<IClassTransformer> {
        private static final long serialVersionUID = 1;

        private final transient IClassTransformer last;

        Line(List<IClassTransformer> others, IClassTransformer last) {
            super(others);
            this.last = last;
        }

        @Override
        public Iterator<IClassTransformer> iterator() {
            Iterator<IClassTransformer> others = super.iterator();
            return new Iterator<IClassTransformer>() {
                private boolean isOver;

                @Override
                public boolean hasNext() {
                    return !isOver;
                }

                @Override
                public IClassTransformer next() {
                    isOver = !others.hasNext();
                    return isOver ? last : others.next();
                }

                @Override
                public void remove() {
                    others.remove();
                }
            };
        }

        /** For a mod that puts a list of its own in this one's place, with all that was in it. */
        @Override
        public Object[] toArray() {
            Object[] all = Arrays.copyOf(super.toArray(), size() + 1, Object[].class);
            all[size()] = last;
            return all;
        }
    }
}
