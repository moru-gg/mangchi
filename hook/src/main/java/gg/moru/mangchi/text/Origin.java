package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Phrase;
import gg.moru.mangchi.core.SourceHash;
import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Where a string comes from: a mod's class has it written, or made it out of what it has written. It belongs
 * to that very string and not to what it says. So the same words from a player have none, and the same words in
 * two mods have two. Only what comes from a server or the world has to do with what it says: {@link Heard}.
 *
 * <p>The game asks for every text it draws, and most strings mods make are there for one frame. So this is one
 * small object for each, put down without a lock; a thread takes away those whose strings are gone.
 */
abstract class Origin extends WeakReference<Object> {
    /** Made out of what was made out of…; each keeps the ones before it alive, and no screen needs more. */
    static final int DEEPEST = 8;
    static final int LONGEST = 4096;

    /** What tells that a string is a text of ours: only what it says, that the game has read it too, or a mod's class. */
    static final int ITS_WORDS = 0;
    static final int THE_GAME = 1;
    static final int A_MOD = 2;

    /** By the identity of their strings; those at the same place are a list. */
    private static final AtomicReferenceArray<Origin> PLACES = new AtomicReferenceArray<>(1 << 16);
    /** How many there were ever, about: threads don't wait for each other to count. */
    private static int made;

    static {
        Thread sweeper = new Thread(Origin::sweep, "mangchi texts");
        sweeper.setDaemon(true);
        sweeper.start();
    }

    /** 0 for what is written as it is. */
    final int depth;
    private volatile Origin next;

    /** What it says in the language it was last asked for in, null for what it always said. */
    private String shown;
    /** Whether that is somebody's own, or has it inside. */
    private boolean isOwn;
    private volatile int language;

    /** @param string one that nobody else has yet */
    Origin(Object string, int depth) {
        super(string);
        this.depth = depth;
        int place = place(string);
        do {
            next = PLACES.get(place);
        } while (!PLACES.compareAndSet(place, next, this));
        made++;
    }

    private static int place(Object string) {
        return System.identityHashCode(string) & PLACES.length() - 1;
    }

    /** Null for what no mod's class has written. */
    static Origin of(Object string) {
        Origin origin = PLACES.get(place(string));
        while (origin != null && origin.get() != string) {
            origin = origin.next;
        }
        return origin;
    }

    /** The same for a string that something is made of. It may be a text of the modpack of which nobody knew. */
    static Origin known(String string) {
        Origin origin = of(string);
        return origin == null ? Drawn.find(string) : origin;
    }

    /** How deep a string made out of these is, and 0 when none of them is a text somebody may translate. */
    static int depthAbove(Object... parts) {
        int depth = 0;
        for (Object part : parts) {
            Origin origin = part instanceof String ? known((String) part) : null;
            depth = origin == null || !origin.isRow() ? depth : Math.max(depth, origin.depth + 1);
        }
        return depth;
    }

    /** What tells that this is ours, or one of those it is made out of. */
    int proof() {
        return A_MOD;
    }

    static int proof(Object... parts) {
        int most = ITS_WORDS;
        for (Object part : parts) {
            Origin origin = part instanceof String ? of(part) : null;
            most = origin == null ? most : Math.max(most, origin.proof());
        }
        return most;
    }

    /** Whether a language file has it, as far as is known. What is made out of others is made out of such. */
    boolean isRow() {
        return true;
    }

    /** What {@code string}, whose origin this is, says in {@code language}. */
    final String in(Language language, String string) {
        int asked = language.number + EnglishNames.spot();
        if (this.language != asked) {
            String translated;
            try {
                translated = translated(language, string);
            } catch (RuntimeException unfit) {
                // What a mod does to its own text, such as a pattern it puts it into, may not work with another.
                translated = null;
            }
            shown = translated;
            isOwn = hasOwn(translated);
            this.language = asked;
        }
        String text = shown;
        return text == null ? string : text;
    }

    /** As {@link #in} has found it last. */
    final boolean isOwn() {
        return isOwn;
    }

    /** Whether there is something in it that somebody has written. @param translated null when it stays as it is */
    boolean hasOwn(String translated) {
        return false;
    }

    /** The same for what something is made of. */
    static boolean hasOwn(Object... parts) {
        for (Object part : parts) {
            Origin origin = part instanceof String ? of(part) : null;
            if (origin != null && origin.hasOwn(origin.shown)) {
                return true;
            }
        }
        return false;
    }

    /** What any string says in {@code language}; the same string where there is nothing for it. */
    static String shown(Language language, String string) {
        Origin origin = string == null ? null : of(string);
        return origin == null ? string : origin.in(language, string);
    }

    /** Null where the language has nothing for it. */
    abstract String translated(Language language, String string);

    /** Takes away what belongs to strings that are gone. Nobody else ever takes one out of a list. */
    private static void sweep() {
        int swept = 0;
        try {
            while (true) {
                Thread.sleep(1000);
                if (made - swept < 1000) {
                    continue;
                }
                swept = made;
                for (int place = 0; place < PLACES.length(); place++) {
                    Origin kept = null;
                    for (Origin origin = PLACES.get(place); origin != null; origin = origin.next) {
                        if (origin.get() != null) {
                            kept = origin;
                        } else if (kept != null) {
                            kept.next = origin.next;
                        } else {
                            PLACES.compareAndSet(place, origin, origin.next);
                        }
                    }
                }
            }
        } catch (InterruptedException end) {
            Thread.currentThread().interrupt();
        }
    }

    /** A text that was read, of which nobody knows more than what it says. */
    static final class Read extends Origin {
        /** Whether all of it is one of ours, and not only a part. */
        final boolean isWhole;
        /** Whether this game has sent it itself, and it was nobody's name there. */
        boolean isSent;

        Read(String string, boolean isWhole) {
            super(string, 0);
            this.isWhole = isWhole;
        }

        @Override
        int proof() {
            return isWhole ? THE_GAME : ITS_WORDS;
        }

        @Override
        String translated(Language language, String string) {
            return isWhole ? Heard.in(language).translated(string) : Found.translation(language, string);
        }
    }

    /** What somebody has called something, whatever that says. */
    static final class Own extends Origin {
        Own(String string) {
            super(string, 0);
        }

        @Override
        boolean hasOwn(String translated) {
            return true;
        }

        @Override
        int proof() {
            return ITS_WORDS;
        }

        @Override
        String translated(Language language, String string) {
            return null;
        }
    }

    /**
     * One of the lines of a sign, which is the modpack's when all of them are. One word is known by the line above or below
     * it, and says nothing by itself.
     */
    static final class OnSign extends Origin {
        private final String[] lines;

        /** @param lines those with a letter in them, from the first to the last */
        OnSign(String string, String[] lines) {
            super(string, 0);
            this.lines = lines;
        }

        @Override
        boolean hasOwn(String translated) {
            return translated == null;
        }

        @Override
        String translated(Language language, String string) {
            for (int i = 0; i < lines.length; i++) {
                boolean isKnown = Phrase.isOne(lines[i]) || isBeside(language, i) || isBeside(language, i + 1);
                if (!isKnown || Named.isOne(lines[i]) || row(language, lines[i]) == null) {
                    return null;
                }
            }
            return row(language, string);
        }

        /** Whether a building has this line below the one before it. */
        private boolean isBeside(Language language, int line) {
            return line > 0 && line < lines.length
                    && language.get(Source.ON_SIGN + SourceHash.hex(lines[line - 1] + "\n" + lines[line])) != null;
        }

        private static String row(Language language, String line) {
            return language.shown(Source.OF_MODPACK + SourceHash.hex(line));
        }
    }

    /** The name of a thing, out of a language file. */
    static final class Name extends Origin {
        private final String key;
        /** The same words as they were in the file. A script may have put them there, and then they are a text of its own. */
        private final String row;

        Name(String string, String key, String row) {
            super(string, 0);
            this.key = key;
            this.row = row;
        }

        @Override
        String translated(Language language, String string) {
            String name = shown(language, row);
            String both = EnglishNames.beside(key, name);
            return both == null && name != row ? name : both;
        }
    }

    /** A text of the modpack, by what it says alone. */
    static final class Found extends Origin {
        Found(String string) {
            super(string, 0);
        }

        @Override
        int proof() {
            return ITS_WORDS;
        }

        @Override
        String translated(Language language, String string) {
            return translation(language, string);
        }

        static String translation(Language language, String string) {
            String shown = language.dictionary.shown(string);
            return shown == string ? null : shown;
        }
    }

    /** A text that is written as it is. */
    static final class Text extends Origin {
        final Source source;

        Text(String string, Source source) {
            super(string, 0);
            this.source = source;
        }

        @Override
        boolean isRow() {
            return source.isRow();
        }

        @Override
        String translated(Language language, String string) {
            return source.in(language);
        }
    }
}
