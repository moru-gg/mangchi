package gg.moru.mangchi.text;

import java.time.temporal.TemporalAccessor;
import java.util.Calendar;
import java.util.Date;
import java.util.Formattable;
import java.util.IllegalFormatException;
import java.util.Locale;

/** Made of a frame and the values in it. A translation is another frame for the same values. */
final class Joined extends Origin {
    /** {@code "Speed: " + speed}, with the frame {@code Speed: %s}; null for what {@code String.format} made. */
    private final Source frame;
    private final String format;
    private final Locale locale;
    private final Object[] values;

    private Joined(String string, int depth, Source frame, String format, Locale locale, Object[] values) {
        super(string, depth);
        this.frame = frame;
        this.format = format;
        this.locale = locale;
        this.values = values;
    }

    /** @param values strings, numbers and the like, in an array nobody else has */
    static void join(String string, Source frame, Object[] values) {
        int depth = Math.max(1, depthAbove(values));
        if (depth <= DEEPEST && string.length() <= LONGEST) {
            new Joined(string, depth, frame, null, null, values);
        }
    }

    /** {@code String.format}, which has to have asked each value only for what Java asks it for. */
    static String format(Locale locale, String format, Object[] values) {
        int depth = values == null ? 0 : Math.max(depthAbove(format), depthAbove(values));
        if (depth == 0 || depth > DEEPEST) {
            return String.format(locale, format, values);
        }
        Object[] once = new Object[values.length];
        for (int i = 0; i < values.length; i++) {
            if (values[i] instanceof Formattable || values[i] instanceof Date || values[i] instanceof Calendar
                    || values[i] instanceof TemporalAccessor) {
                // Java asks these for more than what they say.
                return String.format(locale, format, values);
            }
            once[i] = isPlain(values[i]) ? values[i] : new Once(values[i]);
        }
        String string = String.format(locale, format, once);
        for (Object value : once) {
            if (value instanceof Once) {
                ((Once) value).letGo();
            }
        }
        if (string.length() <= LONGEST) {
            new Joined(string, depth, null, format, locale, once);
        }
        return string;
    }

    /** Whether it always says the same and holds nothing else. */
    private static boolean isPlain(Object value) {
        return value == null || value instanceof String || value instanceof Character || value instanceof Boolean
                || value instanceof Number && value.getClass().getName().matches("java\\.(lang|math)\\.\\w+");
    }

    @Override
    int proof() {
        return frame != null && frame.isRow() ? A_MOD : Math.max(proof(format), proof(values));
    }

    @Override
    boolean hasOwn(String translated) {
        return hasOwn(values);
    }

    @Override
    String translated(Language language, String string) {
        if (frame != null && values.length == 1 && values[0] instanceof String && of(values[0]) == null) {
            String whole = frame.with(language, string);
            if (whole != null) {
                return whole;
            }
        }
        String own = frame == null ? format : frame.text;
        String shown = frame == null ? shown(language, format) : frame.in(language);
        shown = shown == null ? own : shown;
        boolean isSame = shown == own;
        Object[] filled = values;
        for (int i = 0; i < values.length; i++) {
            if (values[i] instanceof String) {
                String value = shown(language, (String) values[i]);
                if (value != values[i]) {
                    filled = filled == values ? values.clone() : filled;
                    filled[i] = value;
                    isSame = false;
                }
            }
        }
        if (isSame) {
            return null;
        }
        if (frame != null) {
            return fill(shown, filled);
        }
        try {
            return String.format(locale, shown, filled);
        } catch (IllegalFormatException wrong) {
            return null;
        }
    }

    /** Null when the values don't fit in {@code frame}. */
    private static String fill(String frame, Object[] values) {
        StringBuilder out = new StringBuilder(frame.length() + 16 * values.length);
        int next = 0;
        for (int i = 0; i < frame.length(); i++) {
            char c = frame.charAt(i);
            if (c != '%') {
                out.append(c);
                continue;
            }
            int end = i + 1;
            while (end < frame.length() && Character.isDigit(frame.charAt(end))) {
                end++;
            }
            int place = -1;
            if (end > i + 1 && end < i + 4 && end < frame.length() && frame.charAt(end) == '$') {
                place = Integer.parseInt(frame.substring(i + 1, end)) - 1;
                i = end;
            }
            char kind = ++i < frame.length() ? frame.charAt(i) : 0;
            if (kind == '%' && place < 0) {
                out.append('%');
                continue;
            }
            place = place < 0 ? next++ : place;
            if (kind != 's' || place < 0 || place >= values.length) {
                return null;
            }
            out.append(values[place]);
        }
        return out.toString();
    }

    /**
     * A mod's object among the values. It is asked what it says once, as Java asks it, and then let go: it may
     * hold the whole world, or say something else the next time.
     */
    private static final class Once {
        private Object object;
        private String said;
        private Integer hash;

        Once(Object object) {
            this.object = object;
        }

        void letGo() {
            object = null;
        }

        @Override
        public String toString() {
            if (said == null && object != null) {
                said = String.valueOf((Object) object.toString());
            }
            if (said == null) {
                throw new NeverAsked();
            }
            return said;
        }

        /** For {@code %h}. */
        @Override
        public int hashCode() {
            if (hash == null && object != null) {
                hash = object.hashCode();
            }
            if (hash == null) {
                throw new NeverAsked();
            }
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            return this == other;
        }
    }

    /** The translation wants to know something that the English did not. */
    private static final class NeverAsked extends RuntimeException {
        private static final long serialVersionUID = 1;
    }
}
