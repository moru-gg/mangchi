package gg.moru.mangchi.font;

import gg.moru.mangchi.core.FontReader;
import gg.moru.mangchi.core.GameFont;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Locations;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.ui.LetterPages;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

/**
 * Until 1.12: there is a picture for every 256 letters of Unicode, one more for those of the Latin alphabet, and a table of how wide
 * each letter is. So the letters are drawn here, and their pictures are where the game looks for its own.
 */
final class Pages implements Way {
    /** Letters in a picture, and pictures. */
    static final int COUNT = 256;

    private final Log log;

    Pages(Log log) {
        this.log = log;
    }

    @Override
    public int scale(Object game) throws ReflectiveOperationException {
        Object window = Names.type("old-window", game).getConstructors()[0].newInstance(game);
        return ((Number) Members.call(window, "old-window.scale")).intValue();
    }

    @Override
    public FontReader reader(Object game) {
        return FontReader.MANGCHI;
    }

    @Override
    public Letters read(GameFont font, Object game) throws ReflectiveOperationException, Refused {
        LetterPages letters = new LetterPages(font);
        Object files = Members.ofType(game, "old-files");
        Locations names = new Locations(Members.field(Members.get(game, "game.font"), "old-font.picture").getType());
        Object latin = names.of("minecraft", "textures/font/ascii.png");
        OwnPages pages = new OwnPages(letters.getSide(), latin, log);
        try {
            for (int page = 0; page < COUNT; page++) {
                int[] those = IntStream.range(page * COUNT, (page + 1) * COUNT).toArray();
                int ours = 0;
                for (int letter : those) {
                    int width = letters.width(letter);
                    // Where it begins and ends, in sixteenths of its square.
                    pages.sizes[letter] = (byte) Math.max(0, 2 * width - 1);
                    ours += width > 0 ? 1 : 0;
                }
                if (ours > 0) {
                    Object name = names.of("minecraft", String.format("textures/font/unicode_page_%02x.png", page));
                    pages.add(name, letters.draw(those, ours < COUNT ? open(files, name) : null), game);
                }
            }
            int[] first = latin();
            for (int i = 0; i < COUNT; i++) {
                pages.widths[i] = letters.width(first[i]);
            }
            byte[] picture = letters.draw(first, open(files, latin));
            if (picture != null) {
                pages.add(latin, picture, game);
            }
            return pages;
        } catch (IOException problem) {
            throw new Refused(problem);
        }
    }

    /** Which letters are in the first of the game's pictures, in their order; 0 for none, and where there is more of a frame than a letter. */
    static int[] latin() {
        StringBuilder all = new StringBuilder("ÀÁÂÈÊËÍÓÔÕÚßãõğİıŒœŞşŴŵžȇ");
        all.setLength(' ');
        for (char letter = ' '; letter <= '~'; letter++) {
            all.append(letter);
        }
        all.append('\0').append("ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜø£Ø×ƒáíóúñÑªº¿®¬½¼¡«»");
        all.setLength(0xE0);
        all.append("αβΓπΣσμτΦΘΩδ∞∅∈∩≡±≥≤⌠⌡÷≈°∙·√ⁿ²");
        all.setLength(COUNT);
        return all.chars().toArray();
    }

    /** One of the game's own pictures, or of a pack above it; null when nobody has one. */
    private static BufferedImage open(Object files, Object name) throws ReflectiveOperationException, IOException {
        for (Method method : files.getClass().getMethods()) {
            if (Names.is("resources.one", method.getName())) {
                Object file;
                try {
                    file = method.invoke(files, name);
                } catch (InvocationTargetException missing) {
                    return null;
                }
                for (Method open : file.getClass().getMethods()) {
                    if (open.getReturnType() == InputStream.class && open.getParameterCount() == 0) {
                        open.setAccessible(true);
                        try (InputStream picture = (InputStream) open.invoke(file)) {
                            return ImageIO.read(picture);
                        }
                    }
                }
            }
        }
        throw new NoSuchMethodException("the game has no resources.one");
    }

    @Override
    public void show(Letters before, Letters letters, Object game) throws ReflectiveOperationException {
        if (before != null && before != letters) {
            ((OwnPages) before).leave(game);
        }
        if (letters != null) {
            ((OwnPages) letters).enter(game);
        }
    }
}
