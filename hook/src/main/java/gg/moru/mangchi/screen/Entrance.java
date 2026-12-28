package gg.moru.mangchi.screen;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.text.Drawn;
import gg.moru.mangchi.text.EnglishNames;
import gg.moru.mangchi.text.Original;
import gg.moru.mangchi.typing.Rewriters;
import gg.moru.mangchi.typing.Typing;
import gg.moru.mangchi.ui.CornerButton;
import gg.moru.mangchi.ui.Glance;
import gg.moru.mangchi.ui.OldKeys;
import gg.moru.mangchi.ui.Screens;
import gg.moru.mangchi.ui.SdlKeys;

/** Where the game's own classes call us. Whatever goes wrong here, the game and the translations go on. */
public final class Entrance {
    private static final int RELEASED = 0;
    private static final int PRESSED = 1;
    private static final int F3 = 292;
    /** No window has this one. */
    private static final long ELSEWHERE = -1;

    private static volatile Game game;
    private static volatile Supply translations;
    /** Null when the game keeps its keys in another way than any we know. */
    private static Keys keys;
    private static Screens screens;
    private static boolean isStarted;
    /** Null before the first screen, and when it has gone wrong; the same for the other. */
    private static CornerButton corner;
    private static Glance glance;
    /** Shows a syllable that no field can show itself. */
    private static Glance beside;
    private static boolean isF3Down;
    private static Press opening;
    private static Press original;
    /** Whether the key for changing texts is down, and for that. */
    private static boolean isEditing;

    private Entrance() {}

    static void open(Game game, Supply translations) {
        Entrance.game = game;
        Entrance.translations = translations;
    }

    /** The game is about to read its options, perhaps for the second time. */
    static void options(Object options) {
        if (keys != null) {
            return;
        }
        try {
            keys = new Keys(options, translations.getKey(), translations.getEditKey(), translations.isEditing());
        } catch (Throwable problem) {
            game.getLog().warn("no key opens the screen", problem);
        }
    }

    /** Somebody has turned something on or off. */
    public static void turn(Supply translations) {
        try {
            if (keys != null && keys.turn(translations.isEditing()) && isStarted) {
                settleEdit();
            }
        } catch (Throwable problem) {
            game.getLog().warn("no key begins the changing of texts", problem);
        }
    }

    private static void settleEdit() throws ReflectiveOperationException {
        if (translations.isEditing() && translations.getEditKey() == null) {
            translations.setEditKey(keys.edit.settle());
        }
    }

    /** @param names which names the game runs under */
    private static Screens screens(int names, ClassLoader loader) {
        if (screens == null) {
            screens = new Screens(game, translations, names, loader, keys == null ? null : keys.open, keys == null ? null : keys.edit, Drawn::text);
        }
        return screens;
    }

    /** A key of the keyboard goes down or up, or stays down, which is said many times a second. */
    public static void key(Object handler, int names, int key, int scan, int action) {
        key(handler, names, key, action, new Object[] {key, scan});
    }

    /** The same until 1.12, where {@code key} has another number. @param handler the game */
    public static void oldKey(Object handler, int names, int key, boolean isDown) {
        key(handler, names, OldKeys.toNew(key), isDown ? PRESSED : RELEASED, new Object[] {key});
    }

    /** The same from 26.1 on, where the game asks with one object. @param key its number, which is SDL's since 26.3 */
    public static void key(Object handler, int names, Object event, int key, int action) {
        key(handler, names, Keys.areSdl() ? SdlKeys.toGlfw(key) : key, action, new Object[] {event});
    }

    /** @param event what the game asks its own keys with whether one of them is meant */
    private static void key(Object handler, int names, int key, int action, Object[] event) {
        if (keys == null || action != PRESSED && action != RELEASED) {
            return;
        }
        if (key == F3) {
            isF3Down = action == PRESSED;
        }
        try {
            boolean opens = keys.isOpen(event);
            if (!opens && keys.isEdit(event)) {
                edit(handler, names, key, action == PRESSED);
                return;
            }
            if (!opens && !keys.isOriginal(event) || action == PRESSED && isForSomethingElse(handler, key)) {
                return;
            }
            if (opens) {
                if (action == PRESSED && opening == null) {
                    opening = new Press(false, game.getLog());
                } else if (action == RELEASED && opening != null) {
                    boolean isShort = opening.end();
                    opening = null;
                    if (isShort) {
                        toggle(screens(names, handler.getClass().getClassLoader()));
                    }
                }
            } else if (action == PRESSED && original == null) {
                original = new Press(true, game.getLog());
            } else if (action == RELEASED && original != null) {
                original.end();
                original = null;
            }
        } catch (Throwable problem) {
            game.getLog().warn("our keys do nothing", problem);
        }
    }

    /** A search on the screen is no reason to do nothing, as long as nobody is writing in it. */
    private static void edit(Object handler, int names, int key, boolean isDown) throws ReflectiveOperationException {
        Object screen = Keys.screen(handler);
        if (isDown) {
            isEditing = !isF3Down && !Keys.areWaiting(screen) && (screens == null || !screens.isWaiting());
            return;
        }
        // Only now it is known where a letter has gone.
        boolean isForUs = isEditing && !(Keys.isLetter(key) && (Typing.isInField(screen) || isOver()));
        isEditing = false;
        if (isForUs) {
            try {
                screens(names, handler.getClass().getClassLoader()).edit();
            } catch (Throwable problem) {
                stop(problem);
            }
        }
    }

    /** What lies over the game's screen goes, and that is as without us. */
    private static void stop(Throwable problem) {
        game.getLog().warn("texts cannot be changed here", problem);
        try {
            screens.end();
        } catch (Throwable another) {
            game.getLog().warn("the game may show something of ours", another);
        }
    }

    /** The screen the game shows; null when that is none. @param handler what hears of the keys, or the game itself */
    public static Object screen(Object handler) throws ReflectiveOperationException {
        return Keys.screen(handler);
    }

    /** Whether somebody writes with a key, chooses it for something, or means what the game does with it and F3. */
    private static boolean isForSomethingElse(Object handler, int key) throws ReflectiveOperationException {
        Object screen = Keys.screen(handler);
        return isF3Down && key != F3 || Keys.areWaiting(screen) || Keys.isWriting(screen, key) || screens != null && screens.isWaiting();
    }

    private static void toggle(Screens screens) {
        try {
            screens.toggle();
        } catch (Throwable problem) {
            game.getLog().warn("the screen does not open", problem);
        }
    }

    /** A screen of the game is drawn, and whatever others lay over it. */
    public static void drawn(Object screen, Object graphics, int names, int mouseX, int mouseY, float partial) {
        if (!isStarted) {
            isStarted = true;
            start(names, screen.getClass().getClassLoader());
        }
        // Below something of ours nobody can press it, and it is no text of the screen's.
        if (corner == null || isOver()) {
            return;
        }
        try {
            corner.draw(screen, graphics, mouseX, mouseY, partial);
        } catch (Throwable problem) {
            corner = null;
            game.getLog().warn("there is no button for the screen", problem);
        }
    }

    /** The first screen of the game: every mod has its keys by now. */
    private static void start(int names, ClassLoader loader) {
        try {
            if (keys != null && translations.getKey() == null) {
                translations.setKey(keys.open.settle());
            }
            if (keys != null) {
                settleEdit();
            }
            Screens ours = screens(names, loader);
            glance = ours.glance();
            beside = ours.beside(Typing::held, Typing::place);
            // Whoever makes a modpack may want his title screen to himself.
            if (translations.isOn("button")) {
                corner = ours.corner(() -> toggle(ours));
            }
        } catch (Throwable problem) {
            game.getLog().warn("there is no button for the screen", problem);
        }
        Rewriters.begin(loader);
        try {
            if (keys != null && keys.areSet()) {
                Original.stayReady(game.getLog());
            }
        } catch (Throwable problem) {
            game.getLog().warn("the first press of the key takes longer", problem);
        }
        try {
            ModsList.addButton(game, loader, Entrance::door);
        } catch (Throwable problem) {
            game.getLog().warn("the list of mods has no button for us", problem);
        }
    }

    /**
     * What a list of mods opens at our line.
     *
     * @param before the list, a screen of the game
     * @return another one, which has ours come up and leads back to it
     */
    public static Object door(Object before) {
        try {
            return screens == null ? before : screens.door(before, () -> toggle(screens));
        } catch (Throwable problem) {
            game.getLog().warn("the list of mods leads nowhere", problem);
            return before;
        }
    }

    /** The game begins to draw a screen. */
    public static void drawing() {
        if (screens != null) {
            try {
                screens.drawing();
            } catch (Throwable problem) {
                stop(problem);
            }
        }
    }

    /** A tooltip begins, or ends. */
    public static void tip(boolean isBeginning) {
        if (screens != null) {
            screens.tip(isBeginning);
        }
    }

    /** All of a frame is drawn but the game's own notices. */
    public static void last(Object graphics) {
        EnglishNames.drawn();
        Drawn.done();
        if (screens != null) {
            try {
                screens.drawn(graphics);
            } catch (Throwable problem) {
                stop(problem);
            }
        }
        glance = draw(glance, graphics, "there are no notices");
        beside = draw(beside, graphics, "a syllable shows only when it is done");
    }

    /** @return null when it is not to be drawn any more */
    private static Glance draw(Glance glance, Object graphics, String otherwise) {
        if (glance == null) {
            return null;
        }
        try {
            glance.draw(graphics);
            return glance;
        } catch (Throwable problem) {
            game.getLog().warn(otherwise, problem);
            return null;
        }
    }

    /**
     * What is being written and in no field yet.
     *
     * @return whether a screen of ours is open, which shows it
     */
    public static boolean composing(String text) {
        return screens != null && screens.composing(text);
    }

    /**
     * The same where nothing says when a screen is drawn with all that others lay over it. Now it is.
     *
     * @param screen the one that is open, or null. Where the mouse is, it has to find out itself.
     */
    public static void last(Object graphics, Object screen, int names) {
        if (screen != null) {
            drawn(screen, graphics, names, -1, -1, 0);
        }
        last(graphics);
    }

    /** @return the window that the game hears of */
    public static long mouse(long window, int button, int action) {
        Typing.clicked();
        boolean isPress = button == 0 && action == PRESSED;
        try {
            boolean isOurs = isPress && glance != null && glance.press()
                    || screens != null && screens.mouse(button, action == PRESSED)
                    || isPress && corner != null && corner.press();
            return isOurs ? ELSEWHERE : window;
        } catch (Throwable problem) {
            glance = null;
            corner = null;
            game.getLog().warn("the mouse does nothing for us", problem);
            return window;
        }
    }

    /**
     * A key goes down or up, or stays down. {@link #key} hears of it as well, whatever this says.
     *
     * @param key by GLFW's number, and less than 0 for one that has none
     * @return whether it is for something of ours that lies over the game's screen
     */
    public static boolean pressed(int key, boolean isDown, boolean control, boolean shift, boolean alt) {
        return screens != null && screens.key(key, isDown, control, shift, alt);
    }

    /** The same for a letter. */
    public static boolean typed(int codePoint) {
        return screens != null && screens.typed(codePoint);
    }

    /** Whether something of ours lies over the game's screen. */
    public static boolean isOver() {
        return screens != null && screens.isOver();
    }
}
