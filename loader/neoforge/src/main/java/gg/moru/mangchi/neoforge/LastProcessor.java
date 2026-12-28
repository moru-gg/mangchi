package gg.moru.mangchi.neoforge;

import gg.moru.mangchi.core.About;
import gg.moru.mangchi.hook.Rewriting;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.neoforged.neoforgespi.transformation.ClassProcessor;
import net.neoforged.neoforgespi.transformation.ClassProcessorIds;
import net.neoforged.neoforgespi.transformation.ProcessorName;

/** Sees each class after everybody else has changed it. */
final class LastProcessor implements ClassProcessor {
    private final Rewriting rewriting;
    private final ModPackages mods;
    /** Null until all of them know each other. */
    private volatile ClassProcessor mixin;

    LastProcessor(Rewriting rewriting, ModPackages mods) {
        this.rewriting = rewriting;
        this.mods = mods;
    }

    @Override
    public ProcessorName name() {
        return new ProcessorName(About.ID, "last");
    }

    @Override
    public Set<ProcessorName> runsAfter() {
        return new HashSet<>(Arrays.asList(ClassProcessorIds.MIXIN, ClassProcessorIds.COMPUTING_FRAMES));
    }

    @Override
    public OrderingHint orderingHint() {
        return OrderingHint.LATE;
    }

    @Override
    public void link(LinkContext context) {
        try {
            Map<?, ?> all = (Map<?, ?>) LinkContext.class.getMethod("processors").invoke(context);
            mixin = (ClassProcessor) all.get(ClassProcessorIds.MIXIN);
        } catch (ReflectiveOperationException changed) {
            // Then every class is looked at, which only takes longer.
        }
    }

    /**
     * NeoForge takes a class apart only when somebody wants it, and says in the log who wants many. So a mod's is
     * looked at here before, which takes far less; one that a mixin changes has to be seen when it has done that.
     */
    @Override
    public boolean handlesClass(SelectionContext context) {
        String type = context.type().getInternalName();
        if (context.empty() || Rewriting.isOwn(type)) {
            return false;
        }
        ClassProcessor mixin = this.mixin;
        if (mixin == null || mixin.handlesClass(context)) {
            return true;
        }
        try {
            return rewriting.wants(type, mods.read(type));
        } catch (IOException unreadable) {
            return true;
        }
    }

    @Override
    public ComputeFlags processClass(TransformationContext context) {
        return rewriting.rewrite(context.node()) ? ComputeFlags.SIMPLE_REWRITE : ComputeFlags.NO_REWRITE;
    }
}
