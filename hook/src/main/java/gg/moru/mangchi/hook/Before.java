package gg.moru.mangchi.hook;

import java.util.HashMap;
import java.util.Map;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/**
 * A class as it was before a rewriter. Mods put things into the game's classes that nobody foresaw, and when Java
 * refuses one of them the game does not start: so what comes out is looked at, and if need be all stays as it was.
 */
final class Before {
    private final ClassNode before = new ClassNode();

    Before(ClassNode node) {
        node.accept(before);
    }

    void restore(ClassNode node) {
        node.access = before.access;
        node.interfaces = before.interfaces;
        node.fields = before.fields;
        node.methods = before.methods;
    }

    /** @throws IllegalStateException when Java would not take a method that is another one now */
    void check(ClassNode node) {
        Map<String, MethodNode> was = new HashMap<>();
        for (MethodNode method : before.methods) {
            was.put(method.name + method.desc, method);
        }
        for (MethodNode method : node.methods) {
            MethodNode old = was.get(method.name + method.desc);
            boolean isSame = old != null && old.instructions.size() == method.instructions.size();
            if (isSame || method.instructions.size() == 0) {
                continue;
            }
            String problem = problem(node.name, method);
            // What cannot be told of the class as it was says nothing about us.
            if (problem != null && (old == null || problem(node.name, old) == null)) {
                throw new IllegalStateException(method.name + method.desc + " would not work: " + problem);
            }
        }
    }

    private static String problem(String type, MethodNode method) {
        // One that a mod has made may lack half of its lists.
        MethodNode copy = new MethodNode(method.access, method.name, method.desc, null, null);
        method.accept(copy);
        try {
            if (analyze(type, copy) == null) {
                return null;
            }
            // Some loaders count the variables only when they write the class.
            for (AbstractInsnNode at : copy.instructions.toArray()) {
                if (at instanceof VarInsnNode) {
                    copy.maxLocals = Math.max(copy.maxLocals, ((VarInsnNode) at).var + 2);
                }
            }
            copy.maxStack += 8;
            String problem = analyze(type, copy);
            if (problem == null) {
                method.maxLocals = copy.maxLocals;
                method.maxStack = copy.maxStack;
            }
            return problem;
        } catch (LinkageError | RuntimeException unknown) {
            return null;
        }
    }

    /** @return what is certainly wrong; null when nothing is */
    private static String analyze(String type, MethodNode method) {
        try {
            new Analyzer<>(new BasicVerifier()).analyze(type, method);
            return null;
        } catch (AnalyzerException problem) {
            Throwable cause = problem.getCause();
            boolean isCertain = cause == null || cause instanceof AnalyzerException || cause instanceof IndexOutOfBoundsException;
            return isCertain ? problem.getMessage() : null;
        }
    }
}
