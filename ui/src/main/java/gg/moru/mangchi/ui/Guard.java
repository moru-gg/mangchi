package gg.moru.mangchi.ui;

import gg.moru.mangchi.core.Log;

/** Stands between the game and an overlay. What goes wrong in there takes it away, and nothing else. */
final class Guard implements Overlay {
    private final Overlay overlay;
    private final Log log;
    private boolean isBroken;

    Guard(Overlay overlay, Log log) {
        this.overlay = overlay;
        this.log = log;
    }

    private void attempt(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException | LinkageError problem) {
            failed(problem);
        }
    }

    @Override
    public void failed(Throwable problem) {
        if (!isBroken) {
            log.warn("the screen does not work here", problem);
        }
        isBroken = true;
    }

    @Override
    public void frame(Canvas canvas, float mouseX, float mouseY) {
        if (!isBroken) {
            attempt(() -> overlay.frame(canvas, mouseX, mouseY));
        }
        if (isBroken) {
            canvas.close();
        }
    }

    @Override
    public void pressed(float x, float y, int button) {
        attempt(() -> overlay.pressed(x, y, button));
    }

    @Override
    public void released(float x, float y, int button) {
        attempt(() -> overlay.released(x, y, button));
    }

    @Override
    public void scrolled(float x, float y, float lines) {
        attempt(() -> overlay.scrolled(x, y, lines));
    }

    @Override
    public boolean key(int key, boolean control, boolean shift, boolean alt) {
        boolean[] isUsed = new boolean[1];
        attempt(() -> isUsed[0] = overlay.key(key, control, shift, alt));
        return isUsed[0];
    }

    @Override
    public void typed(int codePoint) {
        attempt(() -> overlay.typed(codePoint));
    }

    @Override
    public void composing(String text) {
        attempt(() -> overlay.composing(text));
    }

    @Override
    public void closed() {
        attempt(overlay::closed);
    }
}
