package gg.moru.mangchi.ui;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.core.Switch;
import gg.moru.mangchi.core.Translator;
import java.io.IOException;
import java.util.BitSet;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/** Everything that is shown over the game. None of it is loaded before it is needed. */
public final class Screens {
    /** Those that the game does something with on every screen, a picture or the full screen, are its own again if we don't. */
    private static final int F1 = 290;
    private static final int F25 = 314;

    private final Game game;
    private final Supply translations;
    private final int names;
    private final ClassLoader loader;
    private final Hotkey hotkey;
    private final Hotkey editKey;
    private final UnaryOperator<String> shown;
    private Class<?> view;
    private Class<?> viewOver;
    private Class<?> door;
    private volatile Typefaces faces;
    private boolean isReading;
    private Stage open;
    private EditMode editing;
    /** Lies over the game's screen, which goes on below it, and gets the mouse and the keys instead. Null nearly always. */
    private Over over;
    /** What is on it. */
    private Guard front;
    private Thread thread;
    private boolean wantsList;
    /** What went down while that was there. The screen below does not hear either that it comes up. */
    private final BitSet buttons = new BitSet();
    private final BitSet keys = new BitSet();

    /**
     * @param names which names the game runs under, see {@link GameSide}
     * @param hotkey opens and closes our pages; null when this game has no keys for us
     * @param editKey begins and ends {@link #edit}; null for the same reason
     * @param shown what the game makes of a string right before it draws it
     */
    public Screens(
            Game game, Supply translations, int names, ClassLoader loader, Hotkey hotkey, Hotkey editKey, UnaryOperator<String> shown) {
        this.game = game;
        this.translations = translations;
        this.names = names;
        this.loader = loader;
        this.hotkey = hotkey;
        this.editKey = editKey;
        this.shown = shown;
    }

    /** Opens the first page, or closes whichever is open. Not while somebody changes texts, for it would close the screen below. */
    public void toggle() throws ReflectiveOperationException, IOException {
        if (open != null) {
            open.close();
        } else if (editing == null) {
            open(null);
        }
    }

    /** @param works to say of the translation that it does, or does not; null for the first page */
    void open(Boolean works) throws ReflectiveOperationException, IOException {
        if (faces == null) {
            faces = Typefaces.Companion.load();
        }
        open = Pages.Companion.open(faces, translations, game, hotkey, editKey, works, () -> open = null);
        try {
            view(new Guard(open, game.getLog())).open();
        } catch (ReflectiveOperationException | IOException | RuntimeException | Error problem) {
            open = null;
            throw problem;
        }
    }

    /** Has the player change the texts of the screen he is on, or ends that. Nothing while that is off. */
    public void edit() throws ReflectiveOperationException, IOException {
        if (editing != null) {
            editing.close();
            return;
        }
        if (open != null) {
            return;
        }
        if (!translations.isOn(Switch.MORU)) {
            if (faces == null) {
                faces = Typefaces.Companion.load();
            }
            open = Pages.Companion.open(faces, translations, game, hotkey, editKey, null, () -> {
                open = null;
                over = null;
            });
            lay(open);
            return;
        }
        Translator translator = translations.getTranslator();
        if (translator == null) {
            return;
        }
        if (faces == null) {
            faces = Typefaces.Companion.load();
        }
        editing = new EditMode(faces, translations, Words.Companion.of(translations.getLanguage()), translator, editKey, () -> wantsList = true, () -> {
            editing = null;
            over = null;
        });
        lay(editing);
    }

    /** The list of all texts, in the place of the mode and over the same screen. */
    private void list() throws ReflectiveOperationException, IOException {
        Stage list = Pages.Companion.texts(faces, translations, game, hotkey, editKey, () -> {
            open = null;
            over = null;
        });
        if (list != null) {
            end();
            open = list;
            lay(list);
        }
    }

    private void lay(Overlay overlay) throws ReflectiveOperationException, IOException {
        Over view = null;
        try {
            front = new Guard(overlay, game.getLog());
            view = viewOver(front);
            over = view;
            thread = Thread.currentThread();
            view.openOver(shown);
        } catch (ReflectiveOperationException | IOException | RuntimeException | Error problem) {
            if (view == null) {
                overlay.closed();
            } else {
                view.end();
            }
            throw problem;
        }
    }

    /** Whether something lies over the game's screen, or over the world, and gets every key and every letter. */
    public boolean isOver() {
        return over != null;
    }

    /** That goes at once, and the game is as without it. */
    public void end() {
        if (over != null) {
            over.end();
        }
    }

    // What the game tells us in every frame and with every key. All of it is for what lies over its screen.

    /** The game begins to draw a screen. */
    public void drawing() {
        if (over != null) {
            over.drawing();
        }
    }

    /** A tooltip begins or ends. Some mods make those of all their things beside the game. */
    public void tip(boolean isBeginning) {
        if (over != null && thread == Thread.currentThread()) {
            over.tip(isBeginning);
        }
    }

    /** All of a frame is drawn but ours. */
    public void drawn(Object graphics) throws ReflectiveOperationException, IOException {
        if (over != null) {
            over.drawn(graphics);
        }
        if (wantsList) {
            wantsList = false;
            list();
        }
    }

    /** @return whether the game is not to hear of it */
    public boolean mouse(int button, boolean isDown) {
        if (isDown ? over == null : !buttons.get(button)) {
            return false;
        }
        buttons.set(button, isDown);
        if (over != null) {
            over.mouse(button, isDown);
        }
        return true;
    }

    /**
     * @param key by GLFW's number, and less than 0 for one that has none
     * @param isDown also while it stays down, which is said many times a second
     * @return whether the game is not to hear of it
     */
    public boolean key(int key, boolean isDown, boolean control, boolean shift, boolean alt) {
        boolean isOurs = key >= 0 && keys.get(key);
        if (!isDown) {
            if (isOurs) {
                keys.clear(key);
            }
            return isOurs;
        }
        if (over == null) {
            // Down since then: Escape would go on and close the screen below too.
            return isOurs;
        }
        if (!front.key(key, control, shift, alt) && key >= F1 && key <= F25) {
            return false;
        }
        if (key >= 0) {
            keys.set(key);
        }
        return true;
    }

    /** @return whether the game is not to hear of it */
    public boolean typed(int codePoint) {
        if (over != null) {
            front.typed(codePoint);
        }
        return over != null;
    }

    View view(Overlay overlay) throws ReflectiveOperationException, IOException {
        if (view == null) {
            view = GameSide.define("GameScreen", version(), names, loader);
        }
        return (View) view.getConstructor(Overlay.class).newInstance(overlay);
    }

    private Over viewOver(Overlay overlay) throws ReflectiveOperationException, IOException {
        if (viewOver == null) {
            viewOver = GameSide.define("GameOver", version(), names, loader);
        }
        return (Over) viewOver.getConstructor(Overlay.class).newInstance(overlay);
    }

    /** What letters are made of. Read while the game goes on; null until that is done. */
    Typefaces typefaces() {
        if (faces == null && !isReading) {
            isReading = true;
            Thread reading = new Thread(() -> faces = Typefaces.Companion.load(), "mangchi letters");
            reading.setDaemon(true);
            reading.start();
        }
        return faces;
    }

    /** Whether the next key that is pressed is the one that somebody wants for this. */
    public boolean isWaiting() {
        return open != null && open.isWaiting();
    }

    /**
     * @param text a syllable that is not done yet
     * @return whether a screen of ours is open, which shows it
     */
    public boolean composing(String text) {
        Overlay front = open == null ? editing : open;
        if (front != null) {
            front.composing(text);
        }
        return front != null;
    }

    /** @param open what the button does */
    public CornerButton corner(Runnable open) throws ReflectiveOperationException, IOException {
        Supplier<String> label = () -> {
            Words words = Words.Companion.of(translations.getLanguage());
            return translations.isOn(Switch.MORU) ? words.getCorner() : words.getCornerOff();
        };
        BooleanSupplier hasNews = translations::hasNews;
        return (CornerButton) GameSide.define("GameCorner", version(), names, loader)
                .getConstructor(Runnable.class, Supplier.class, BooleanSupplier.class).newInstance(open, label, hasNews);
    }

    /**
     * @param before the game's screen to go back to
     * @param open opens ours
     */
    public Object door(Object before, Runnable open) throws ReflectiveOperationException, IOException {
        if (door == null) {
            door = GameSide.define("GameDoor", version(), names, loader);
        }
        return door.getConstructor(Object.class, Runnable.class).newInstance(before, open);
    }

    public Glance glance() {
        return new Notifier(this, translations, game, hotkey);
    }

    /**
     * @param text what is being written beside a field, or nothing. Asked with every frame.
     * @param place of the field, as the game counts: its left edge, its upper and its lower one. Null when nobody knows.
     */
    public Glance beside(Supplier<String> text, Supplier<int[]> place) {
        return new Beside(this, text, place);
    }

    /** The first game that is drawn like this one. */
    private String version() throws IOException {
        return game.like(GameSide.versions());
    }
}
