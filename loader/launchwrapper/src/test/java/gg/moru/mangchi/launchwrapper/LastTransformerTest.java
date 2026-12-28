package gg.moru.mangchi.launchwrapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.launchwrapper.IClassTransformer;
import org.junit.jupiter.api.Test;

class LastTransformerTest {
    private static IClassTransformer named(String name) {
        return new IClassTransformer() {
            @Override
            public byte[] transform(String hidden, String shown, byte[] type) {
                return type;
            }

            @Override
            public String toString() {
                return name;
            }
        };
    }

    /** As LaunchWrapper asks them. */
    private static List<String> asked(Iterable<IClassTransformer> transformers) {
        List<String> names = new ArrayList<>();
        for (IClassTransformer one : transformers) {
            names.add(one.toString());
        }
        return names;
    }

    @Test
    void whoeverComesLaterIsAskedBeforeUs() {
        List<IClassTransformer> line = new LastTransformer.Line(Arrays.asList(named("a"), named("b")), named("ours"));
        assertEquals(Arrays.asList("a", "b", "ours"), asked(line));
        line.add(named("mixin"));
        assertEquals(Arrays.asList("a", "b", "mixin", "ours"), asked(line));
        assertEquals(Collections.singletonList("ours"), asked(new LastTransformer.Line(Collections.emptyList(), named("ours"))));
    }

    @Test
    void forgeFindsItsOwnWhereItHasPutIt() {
        List<IClassTransformer> line = new LastTransformer.Line(Collections.singletonList(named("a")), named("ours"));
        IClassTransformer own = named("forge");
        line.add(own);
        List<IClassTransformer> seen = Collections.unmodifiableList(line);
        assertSame(own, seen.get(seen.size() - 1));
    }

    @Test
    void aListInItsPlaceHasUsToo() {
        List<IClassTransformer> line = new LastTransformer.Line(Collections.singletonList(named("a")), named("ours"));
        assertEquals(Arrays.asList("a", "ours"), asked(new ArrayList<>(line)));
    }
}
