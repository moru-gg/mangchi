package gg.moru.mangchi.hook;

import gg.moru.mangchi.core.About;
import gg.moru.mangchi.core.Log;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/** All rewriters, for a loader's way in to run classes through. Whatever one does wrong, the class stays. */
public final class Rewriting {
    private static final String OWN = About.PACKAGE.replace('.', '/') + "/";

    /** A class without anything in it. */
    private static final byte[] EMPTY = {(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, 0, 0, 0, 52, 0, 1};

    private static final int MOST_FAILURES = 5;

    private final List<ClassRewriter> rewriters;
    private final Origins origins;
    private final Log log;
    private final AtomicInteger failures = new AtomicInteger();

    public Rewriting(List<ClassRewriter> rewriters, Origins origins, Log log) {
        this.rewriters = rewriters;
        this.origins = origins;
        this.log = log;
    }

    /** Our own classes load while others are rewritten, so they never are. */
    public static boolean isOwn(String type) {
        return type.startsWith(OWN);
    }

    /** @return whether anyone changed {@code node} */
    public boolean rewrite(ClassNode node) {
        boolean changed = false;
        for (ClassRewriter rewriter : rewriters) {
            Before before = null;
            try {
                // One of those we know by name. The others only have texts in them, and there are tens of thousands.
                before = rewriter.wants(node.name, EMPTY) ? new Before(node) : null;
                if (rewriter.rewrite(node, origins)) {
                    if (before != null) {
                        before.check(node);
                    }
                    changed = true;
                }
            } catch (Throwable problem) {
                failed(node.name, problem);
                if (before != null) {
                    before.restore(node);
                }
            }
        }
        return changed;
    }

    /** What goes wrong with one class may go wrong with all of them, and there are tens of thousands. */
    private void failed(String type, Throwable problem) {
        int count = failures.incrementAndGet();
        if (count <= MOST_FAILURES) {
            log.warn("could not change " + type, problem);
        }
        if (count == MOST_FAILURES) {
            log.info("says nothing about any more of these");
        }
    }

    /** The class to define instead, or {@code type} itself. */
    public byte[] rewrite(String name, byte[] type) {
        try {
            if (type == null || !wanted(name, type)) {
                return type;
            }
            ClassNode node = new ClassNode();
            new ClassReader(type).accept(node, 0);
            if (!rewrite(node)) {
                return type;
            }
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            return writer.toByteArray();
        } catch (Throwable problem) {
            failed(name, problem);
            return type;
        }
    }

    /** For a loader that asks before it reads a class itself. @param type null when nobody knows what is in it */
    public boolean wants(String name, byte[] type) {
        try {
            return wanted(name, type == null ? EMPTY : type);
        } catch (RuntimeException problem) {
            failed(name, problem);
            return false;
        }
    }

    private boolean wanted(String name, byte[] type) {
        for (ClassRewriter rewriter : rewriters) {
            if (rewriter.wants(name, type)) {
                return true;
            }
        }
        return false;
    }
}
