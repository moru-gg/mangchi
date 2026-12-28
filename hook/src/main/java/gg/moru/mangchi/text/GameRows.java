package gg.moru.mangchi.text;

import gg.moru.mangchi.core.GameTexts;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.core.TextRows;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** All texts of the game, put together when somebody asks for them and gone when nobody has them any more. */
final class GameRows implements GameTexts {
    private final Supply translations;
    private WeakReference<TextRows> last = new WeakReference<>(null);
    /** Those that are on their way, or null. */
    private CompletableFuture<TextRows> coming;
    /** What the language said that they are of. */
    private WeakReference<Map<String, String>> of = new WeakReference<>(null);

    GameRows(Supply translations) {
        this.translations = translations;
    }

    @Override
    public synchronized CompletableFuture<TextRows> rows() {
        CompletableFuture<TextRows> rows = new CompletableFuture<>();
        try {
            Map<String, String> shown = Edited.under();
            if (of.get() == shown && coming != null) {
                return coming;
            }
            TextRows known = of.get() == shown ? last.get() : null;
            if (known != null) {
                return known.getAsked();
            }
            of = new WeakReference<>(shown);
            coming = rows;
            GameLanguage.beside(() -> make(shown, rows));
        } catch (ReflectiveOperationException | RuntimeException problem) {
            rows.completeExceptionally(problem);
        }
        return rows;
    }

    @Override
    public CompletableFuture<List<String>> asked(boolean isInTooltip) {
        return Asked.next(isInTooltip);
    }

    private void make(Map<String, String> shown, CompletableFuture<TextRows> rows) {
        try {
            TextRows made = translations.rows(LanguageFiles.englishRows(), LanguageFiles.packs(), shown, () -> Drawn.language().dictionary.seen());
            synchronized (this) {
                // Something may have been changed since.
                made.show(Edited.own());
                made.setAsked(rows);
                last = new WeakReference<>(made);
                coming = coming == rows ? null : coming;
            }
            rows.complete(made);
        } catch (ReflectiveOperationException | RuntimeException problem) {
            synchronized (this) {
                coming = coming == rows ? null : coming;
            }
            GameLanguage.log().warn("nobody can look through the texts of the game", problem);
            rows.completeExceptionally(problem);
        }
    }

    /** The game shows these now over its translations. */
    synchronized void show(Map<String, String> own) {
        TextRows rows = last.get();
        if (rows != null) {
            rows.show(own);
        }
    }
}
