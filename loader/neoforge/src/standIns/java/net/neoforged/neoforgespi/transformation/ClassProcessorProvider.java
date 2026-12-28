package net.neoforged.neoforgespi.transformation;

public interface ClassProcessorProvider {
    void createProcessors(Context context, Collector collector);

    interface Collector {
        void add(ClassProcessor processor);
    }

    final class Context {
        private Context() {}
    }
}
