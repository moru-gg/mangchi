package net.neoforged.neoforgespi.transformation;

import java.util.Set;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

public interface ClassProcessor {
    ProcessorName name();

    Set<ProcessorName> runsAfter();

    OrderingHint orderingHint();

    void link(LinkContext context);

    boolean handlesClass(SelectionContext context);

    ComputeFlags processClass(TransformationContext context);

    enum OrderingHint { EARLY, DEFAULT, LATE }

    enum ComputeFlags { NO_REWRITE, SIMPLE_REWRITE, COMPUTE_MAXS, COMPUTE_FRAMES }

    /** Has {@code processors()} too, which gives a type of Java 21. */
    final class LinkContext {
        private LinkContext() {}
    }

    final class SelectionContext {
        private SelectionContext() {}

        public Type type() {
            throw new UnsupportedOperationException();
        }

        public boolean empty() {
            throw new UnsupportedOperationException();
        }
    }

    final class TransformationContext {
        private TransformationContext() {}

        public ClassNode node() {
            throw new UnsupportedOperationException();
        }
    }
}
