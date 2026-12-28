package gg.moru.mangchi.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.UnaryOperator;

/** Writes down what the screen below says in a frame, and where. The game's font is asked for that as it draws. */
public final class Spots {
    /** How far back the same line is looked for: a mod that gives its letters an edge draws all lines of it first. */
    private static final int FEW = 32;

    private final UnaryOperator<String> shown;
    private List<Spot> now = new ArrayList<>();
    private int across;
    private int down;
    /** In how many tooltips the game is, one inside of the other, and which one that is. */
    private int tips;
    private int tooltip;
    /** Runs with the first line of a frame. */
    private Runnable first;
    private Throwable problem;

    /** @param shown what the game makes of a string right before it draws it */
    public Spots(UnaryOperator<String> shown) {
        this.shown = shown;
    }

    /** A frame begins, in a window of this size. */
    public void begin(int across, int down) {
        begin(across, down, null);
    }

    /** @param first runs as soon as something is written; null for nothing */
    public void begin(int across, int down, Runnable first) {
        this.first = first;
        this.across = across;
        this.down = down;
        now = new ArrayList<>();
        tips = 0;
        tooltip = 0;
    }

    /** @return all of it, the uppermost last */
    public List<Spot> end() {
        List<Spot> all = now;
        now = Collections.emptyList();
        return all;
    }

    /** The number of the tooltip that is being drawn; 0 while it is none. */
    public int tooltip() {
        return tips == 0 ? 0 : tooltip;
    }

    /** A tooltip begins or ends. Those that only call another one are the same. */
    public void tip(boolean isBeginning) {
        if (!isBeginning) {
            tips = Math.max(0, tips - 1);
        } else if (tips++ == 0) {
            tooltip++;
        }
    }

    /** A string as it is seen when it is drawn: the game takes {@code §} and the sign behind it for a color. */
    public String seen(String drawn) {
        String text = shown.apply(drawn);
        if (text.indexOf('\u00A7') < 0) {
            return text;
        }
        StringBuilder letters = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\u00A7') {
                i++;
            } else {
                letters.append(text.charAt(i));
            }
        }
        return letters.toString();
    }

    /**
     * A line is there, or as much of it as {@code cut} lets one see.
     *
     * @param cut left, top, right and bottom; null for all of it
     * @param tooltip as {@link #tooltip} was when it was drawn
     */
    public void add(String text, float left, float top, float right, float bottom, float[] cut, int tooltip) {
        if (first != null) {
            Runnable begins = first;
            first = null;
            begins.run();
        }
        float fromX = Math.max(left, cut == null ? 0 : Math.max(0, cut[0]));
        float fromY = Math.max(top, cut == null ? 0 : Math.max(0, cut[1]));
        float toX = Math.min(right, cut == null ? across : Math.min(across, cut[2]));
        float toY = Math.min(bottom, cut == null ? down : Math.min(down, cut[3]));
        if (fromX >= toX || fromY >= toY || text.trim().isEmpty()) {
            return;
        }
        // The same once more, a pixel beside: a shadow, or an edge around the letters.
        float near = (bottom - top) / 4;
        for (int i = now.size() - 1; i >= Math.max(0, now.size() - FEW); i--) {
            Spot last = now.get(i);
            if (last.tooltip == tooltip && Math.abs(last.left - fromX) <= near && Math.abs(last.top - fromY) <= near && last.text.equals(text)) {
                now.remove(i);
                break;
            }
        }
        now.add(new Spot(text, fromX, fromY, toX, toY, tooltip));
    }

    /** This does not work here. The game goes on. */
    public void failed(Throwable problem) {
        this.problem = problem;
    }

    /** Null as long as nothing went wrong. */
    public Throwable problem() {
        return problem;
    }
}
