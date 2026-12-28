package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Phrase;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * The marked texts the game has just written out for a player. Since 1.20.5 it reads them again at once even when
 * that player sits at the same computer, and would have new strings of which nobody knows anything. It gets these
 * instead. Not for longer than it takes: after that the same words may be a name somebody gave a chest.
 */
final class Sent {
    /** All quests of a modpack go out at once. */
    private static final int MOST = 1 << 16;
    /** A large modpack may stand still for a while when somebody comes into the world. */
    private static final long ON_ITS_WAY = TimeUnit.SECONDS.toNanos(30);
    /** For one word, which so many things are called. */
    private static final long WORD_ON_ITS_WAY = TimeUnit.SECONDS.toNanos(3);

    private static final Map<String, Sent> TEXTS = new ConcurrentHashMap<>();
    /** What somebody has called something, which may say the same as one of the others. */
    private static final Map<String, Sent> NAMES = new ConcurrentHashMap<>();
    private static final Queue<Sent> LATEST = new ArrayDeque<>();

    private final String text;
    private final Map<String, Sent> among;
    private final long since;

    private Sent(String text, Map<String, Sent> among, long since) {
        this.text = text;
        this.among = among;
        this.since = since;
    }

    static void add(String text, boolean isName, long now) {
        Sent sent = new Sent(text, isName ? NAMES : TEXTS, now);
        sent.among.put(text, sent);
        synchronized (LATEST) {
            LATEST.add(sent);
            for (Sent oldest; (oldest = LATEST.peek()) != null && (LATEST.size() > MOST || now - oldest.since > ON_ITS_WAY); ) {
                LATEST.remove();
                oldest.among.remove(oldest.text, oldest);
            }
        }
    }

    /** The string that says the same and was written out a moment ago, or null. It is no name of anybody's. */
    static String find(String text, long now) {
        return find(TEXTS, text, now);
    }

    static boolean isName(String text, long now) {
        return find(NAMES, text, now) != null;
    }

    /** The same, or somebody's name if that was written out later. */
    static String last(String text, long now) {
        Sent sent = TEXTS.get(text);
        Sent name = NAMES.get(text);
        return find(name != null && (sent == null || name.since - sent.since >= 0) ? NAMES : TEXTS, text, now);
    }

    private static String find(Map<String, Sent> among, String text, long now) {
        Sent sent = among.get(text);
        return sent == null || now - sent.since > (Phrase.isOne(text) ? ON_ITS_WAY : WORD_ON_ITS_WAY) ? null : sent.text;
    }
}
