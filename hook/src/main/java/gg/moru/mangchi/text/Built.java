package gg.moru.mangchi.text;

import java.util.Arrays;
import java.util.List;

/** Put together piece by piece, some of them texts: with a {@code StringBuilder}, or by joining a list. */
final class Built extends Origin {
    private static final int MOST = 64;

    private final String[] texts;
    /** Where each begins in the string. */
    private final int[] places;

    private Built(String string, int depth, String[] texts, int[] places) {
        super(string, depth);
        this.texts = texts;
        this.places = places;
    }

    /**
     * @param texts those that went into {@code string}, in this order; what is not in it any more is left out
     * @param placed where each was put, if that is known; the string may have been changed since
     */
    static void of(String string, List<String> texts, List<Integer> placed) {
        if (string.length() > LONGEST || texts.size() > MOST) {
            return;
        }
        String[] found = new String[texts.size()];
        int[] places = new int[found.length];
        int count = 0;
        int depth = 1;
        int next = 0;
        for (int i = 0; i < texts.size(); i++) {
            String text = texts.get(i);
            int place = placed != null && placed.get(i) >= next && string.startsWith(text, placed.get(i))
                    ? placed.get(i) : string.indexOf(text, next);
            Origin origin = place < 0 ? null : of(text);
            if (origin == null) {
                continue;
            }
            next = place + text.length();
            if (origin instanceof Built) {
                // Its pieces are pieces of this one: a text that grows in a loop gets no deeper.
                Built inner = (Built) origin;
                int size = count + inner.texts.length + texts.size();
                if (size > 2 * MOST) {
                    return;
                }
                found = Arrays.copyOf(found, size);
                places = Arrays.copyOf(places, size);
                for (int j = 0; j < inner.texts.length; j++) {
                    found[count] = inner.texts[j];
                    places[count++] = place + inner.places[j];
                }
                depth = Math.max(depth, inner.depth);
            } else {
                found[count] = text;
                places[count++] = place;
                depth = Math.max(depth, origin.depth + 1);
            }
        }
        if (count > 0 && count <= MOST && depth <= DEEPEST) {
            new Built(string, depth, Arrays.copyOf(found, count), Arrays.copyOf(places, count));
        }
    }

    @Override
    int proof() {
        return proof((Object[]) texts);
    }

    @Override
    boolean hasOwn(String translated) {
        return hasOwn((Object[]) texts);
    }

    @Override
    String translated(Language language, String string) {
        StringBuilder out = null;
        int next = 0;
        for (int i = 0; i < texts.length; i++) {
            String shown = shown(language, texts[i]);
            if (shown != texts[i]) {
                out = out == null ? new StringBuilder(string.length() + 16) : out;
                out.append(string, next, places[i]).append(shown);
                next = places[i] + texts[i].length();
            }
        }
        return out == null ? null : out.append(string, next, string.length()).toString();
    }
}
