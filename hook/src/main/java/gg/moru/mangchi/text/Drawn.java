package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Phrase;
import gg.moru.mangchi.core.SourceHash;
import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Called by the game's own classes where they draw or measure a text. */
public final class Drawn {
    /** The one that is on. */
    private static volatile Language language = Language.NONE;
    /**
     * For as long as the original is shown: in English what was in another language already when it came to us, as the
     * pages of a guide book are. By what it says, for a book makes strings of its own out of them.
     */
    private static volatile Map<String, String> originals;
    /** The thread that draws. What another one asks for may be on its way into the world, and has to stay as it is. */
    private static volatile Thread game;
    /** Whether anything was drawn yet. */
    private static boolean isUp;
    /** In how many places we are, one inside of the other, where the game shows what somebody has written himself. */
    private static int own;
    /** The same for what a chest is called, which is the modpack's when all of it is. */
    private static int boxes;
    /**
     * The same for what people say to each other: that has nothing to do with the modpack, whoever has read it. A bit for
     * each text with a key that we are in, the innermost last, and 1 for one that is around a message.
     */
    private static long said;
    /**
     * What somebody has written, of all that was drawn in this frame, the latest over the first. The game makes strings of its
     * own of a component before it draws it, and others do so too. They say the same, and have no mark.
     */
    private static final String[] OWN = new String[16];
    private static int owns;

    private Drawn() {}

    static void use(Language on) {
        language = on;
    }

    static Language language() {
        return language;
    }

    /** @param texts null when it is over */
    public static void showOriginals(Map<String, String> texts) {
        originals = texts;
    }

    public static boolean isOriginal() {
        return originals != null;
    }

    /** This thread is the one that draws. */
    static void here() {
        game = Thread.currentThread();
    }

    /** A frame is done. */
    public static void done() {
        isUp = true;
        own = 0;
        boxes = 0;
        said = 0;
        owns = 0;
        Asked.done();
    }

    /** The translation of a text of a mod or of the modpack, and any other string as it is. */
    public static String text(String string) {
        if (string == null) {
            return null;
        }
        String shown = translated(string);
        Map<String, String> originals = Drawn.originals;
        return originals == null || shown != string ? shown : originals.getOrDefault(string, string);
    }

    private static String translated(String string) {
        Language on = language;
        Origin origin = Origin.of(string);
        if (isLooking()) {
            String shown = origin == null ? on.dictionary.shown(string) : origin.in(on, string);
            if (origin != null && origin.isOwn()) {
                OWN[owns++ % OWN.length] = shown;
            }
            return origin == null && shown != string && isOfOwn(string) ? string : shown;
        }
        return origin == null || isOwn(origin.proof(), string) ? string : origin.in(on, string);
    }

    /** Whether somebody may have written a text here that says the same as one of ours. */
    private static boolean isOwn(int proof, String string) {
        // Of those that the game has read, one word may be the name of a box all the same.
        return proof == Origin.ITS_WORDS || proof == Origin.THE_GAME && isHere() && (own != 0 || said != 0 || !Phrase.isOne(string));
    }

    /** Whether {@code text}, which has no mark, was made of what somebody has written, and that just now. */
    private static boolean isOfOwn(String text) {
        for (int i = Math.min(owns, OWN.length); --i >= 0; ) {
            if (OWN[i].contains(text) || text.contains(OWN[i]) && Phrase.isOne(OWN[i]) && !Kept.isStory(text)) {
                return true;
            }
        }
        return false;
    }

    /** Whether a text of which nobody knows anything may be one of the modpack's here. */
    static boolean isLooking() {
        return own == 0 && boxes == 0 && said == 0 && isHere();
    }

    /** Whether this thread is the one that draws. */
    static boolean isHere() {
        return Thread.currentThread() == game;
    }

    /** What is drawn from here on to {@link #ownEnds} somebody has written himself, whatever it says. */
    public static void own() {
        own += isHere() ? 1 : 0;
    }

    public static void ownEnds() {
        own -= isHere() ? 1 : 0;
    }

    /** The same for a screen that shows what is written as well as what somebody writes. */
    public static void own(boolean isWritten) {
        own += isWritten && isHere() ? 1 : 0;
    }

    public static void ownEnds(boolean isWritten) {
        own -= isWritten && isHere() ? 1 : 0;
    }

    /** From here on to {@link #boxEnds} there is what somebody or the modpack has called a chest. */
    public static void box() {
        boxes += isHere() ? 1 : 0;
    }

    public static void boxEnds() {
        boxes -= isHere() ? 1 : 0;
    }

    /** The game shows a text with this key from here on to {@link #saidEnds}. */
    public static void said(String key) {
        if (isHere()) {
            said = said << 1 | (isMessage(key) ? 1 : 0);
        }
    }

    public static void saidEnds() {
        said >>>= isHere() ? 1 : 0;
    }

    /** {@code <Steve> Good luck!}, where the game itself has only what is around it. */
    static boolean isMessage(String key) {
        return key.startsWith("chat.type.") && !key.startsWith("chat.type.advancement") && !key.equals("chat.type.admin")
                // 'My world' will be lost forever!
                || key.startsWith("commands.message.display.") || key.startsWith("selectWorld.");
    }

    /** Whether {@code text} would be translated somewhere, because it says what the modpack or the code of a mod says. */
    static boolean isOurs(String text) {
        Language on = language;
        return on.get(Source.OF_MODPACK + SourceHash.hex(text)) != null || on.dictionary.shown(text) != text
                || Heard.in(on).knows(text);
    }

    /**
     * Has a string that a mod makes something of now, to show that, know that it is a text of the modpack: so what is
     * made of it is the same of the translation. Null if it is none. While the game starts there are too many of them.
     */
    static Origin find(String string) {
        if (!isUp || !isLooking()) {
            return null;
        }
        return language.dictionary.shown(string) == string || isOfOwn(string) ? null : new Origin.Found(string);
    }

    /** The translation of a text a file of the modpack has, such as a quest, for those who take texts apart. */
    public static String shown(String text) {
        String shown = text == null ? null : Source.ofModpack(text).in(language);
        return shown == null ? text : shown;
    }

    /**
     * What a tooltip says that its mod has cut into lines. The finder has those that are written one behind the
     * other as one text, for a translator needs the whole sentence. It may come back in more lines or fewer.
     */
    public static List<String> lines(List<String> lines) {
        Language on = language;
        String mod = modOf(lines);
        List<String> shown = new ArrayList<>(lines.size());
        int from = 0;
        while (from < lines.size()) {
            String text = null;
            int to = lines.size();
            while (to > from + 1) {
                String whole = String.join("\n", lines.subList(from, to));
                // Cut apart by the mod's library, it has no mark left, and only what it says tells whose it is.
                text = mod == null ? Heard.in(on).translated(whole) : new Source(mod, whole).in(on);
                if (text != null) {
                    break;
                }
                to--;
            }
            if (text == null) {
                shown.add(text(lines.get(from)));
            } else {
                // A language file from before 1.13 has no line breaks, only what stands for one.
                Collections.addAll(shown, text.replace("\\n", "\n").split("\n"));
            }
            from = to;
        }
        return shown;
    }

    /** Null if no mod has written any of these. */
    private static String modOf(List<String> lines) {
        for (String line : lines) {
            Origin origin = line == null ? null : Origin.of(line);
            if (origin instanceof Origin.Text) {
                return ((Origin.Text) origin).source.mod;
            }
        }
        return null;
    }

    /** What goes into an edit box is somebody's to change from then on. */
    public static String edited(String string) {
        return string == null || Origin.of(string) == null ? string : new String(string);
    }

    /** Links the call by which the font asks for as much of a text as fits; {@code game} is what it called. */
    public static CallSite cut(MethodHandles.Lookup caller, String name, MethodType type, MethodHandle game)
            throws ReflectiveOperationException {
        MethodType plain = MethodType.methodType(String.class, Object.class, String.class, int.class, Object.class);
        MethodHandle cut = MethodHandles.lookup()
                .findStatic(Drawn.class, "cut", plain.insertParameterTypes(0, MethodHandle.class));
        return new ConstantCallSite(cut.bindTo(game.asType(plain)).asType(type));
    }

    static String cut(MethodHandle game, Object splitter, String text, int width, Object style) throws Throwable {
        String shown = text(text);
        return fitting(text, shown, (String) game.invokeExact(splitter, shown, width, style));
    }

    /** What a mod gets that has asked for as much of {@code text} as fits. @param fits that much of {@code shown} */
    public static String fitting(String text, String shown, String fits) {
        if (shown == text) {
            return fits;
        }
        if (Origin.of(text) == null) {
            new Origin.Found(text);
        }
        return Part.fitting(text, shown, fits);
    }
}
