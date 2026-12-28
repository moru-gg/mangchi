package gg.moru.mangchi.font;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Names;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** The letters of the player's font in pictures as the game until 1.12 has them. In between are those of its own that the font doesn't have. */
final class OwnPages implements Way.Letters {
    /** What each letter takes of its square, in the way the game has it; 0 for one that is its own. */
    final byte[] sizes = new byte[Pages.COUNT * Pages.COUNT];
    /** The same for the picture {@link #latin}, in the game's pixels. */
    final int[] widths = new int[Pages.COUNT];
    /** How the first of the game's pictures is called. */
    final Object latin;

    /** Pixels from left to right in each picture, and from top to bottom. */
    private final int side;
    private final Log log;
    private final Map<Object, Picture> pictures = new HashMap<>();

    /** What the game's fonts had in their tables, by the table, for as long as ours is there. Only on the game's thread. */
    private final Map<Object, Object> own = new IdentityHashMap<>();

    OwnPages(int side, Object latin, Log log) {
        this.side = side;
        this.latin = latin;
        this.log = log;
    }

    /** @param picture how opaque each of its pixels is */
    void add(Object name, byte[] picture, Object game) throws ReflectiveOperationException, IOException {
        // Most of them nobody ever sees, and without this they take as much as a small modpack.
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        Deflater deflater = new Deflater(Deflater.BEST_SPEED);
        try (DeflaterOutputStream out = new DeflaterOutputStream(packed, deflater)) {
            out.write(picture);
        } finally {
            deflater.end();
        }
        pictures.put(name, new Picture(packed.toByteArray(), Names.type("old-picture", game)));
    }

    // The rest only on the game's thread.

    void enter(Object game) throws ReflectiveOperationException {
        Map<Object, Object> textures = textures(game);
        Class<?> texture = Names.type("texture", game);
        for (Map.Entry<Object, Picture> one : pictures.entrySet()) {
            Object ours = one.getValue().forGame;
            Object theirs = textures.put(one.getKey(), ours);
            if (theirs != ours && texture.isInstance(theirs)) {
                Members.call(theirs, "texture.release");
            }
        }
        own.clear();
        for (Object font : fonts(game)) {
            byte[] sizes = (byte[]) keep(Members.get(font, "old-font.sizes"));
            for (int letter = 0; letter < sizes.length; letter++) {
                if (this.sizes[letter] != 0) {
                    sizes[letter] = this.sizes[letter];
                }
            }
            if (latin.equals(Members.get(font, "old-font.picture"))) {
                changeWidths(font, game);
            }
        }
    }

    /** OptiFine has one more table of them than the game. */
    private void changeWidths(Object font, Object game) throws ReflectiveOperationException {
        for (Field field : Names.type("old-font", game).getDeclaredFields()) {
            if (field.getType() == int[].class || field.getType() == float[].class) {
                field.setAccessible(true);
                Object table = field.get(font);
                if (Array.getLength(table) == Pages.COUNT) {
                    keep(table);
                    for (int i = 0; i < Pages.COUNT; i++) {
                        if (widths[i] > 0) {
                            // Here the empty pixel behind it counts too.
                            Array.setInt(table, i, widths[i] + 1);
                        }
                    }
                }
            }
        }
    }

    private Object keep(Object table) {
        int length = Array.getLength(table);
        Object copy = Array.newInstance(table.getClass().getComponentType(), length);
        System.arraycopy(table, 0, copy, 0, length);
        own.put(table, copy);
        return table;
    }

    void leave(Object game) throws ReflectiveOperationException {
        // It loads its own again when it needs one.
        textures(game).keySet().removeAll(pictures.keySet());
        own.forEach((table, before) -> System.arraycopy(before, 0, table, 0, Array.getLength(before)));
        own.clear();
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> textures(Object game) throws ReflectiveOperationException {
        return (Map<Object, Object>) Members.get(Members.ofType(game, "textures"), "textures.by-name");
    }

    /** The game's own, and those of mods, which are told when the game reads its packs. All of them share the pictures. */
    private static Set<Object> fonts(Object game) throws ReflectiveOperationException {
        Set<Object> fonts = Collections.newSetFromMap(new IdentityHashMap<>());
        fonts.add(Members.get(game, "game.font"));
        Class<?> type = Names.type("old-font", game);
        for (Object told : (List<?>) Members.get(Members.ofType(game, "old-files"), "old-packs.told")) {
            if (type.isInstance(told)) {
                fonts.add(told);
            }
        }
        return fonts;
    }

    @Override
    public void close() {
        pictures.values().forEach(Picture::close);
    }

    /** One that the graphics card gets when the game needs it the first time. */
    private final class Picture implements InvocationHandler {
        private final byte[] packed;
        /** What the game gets: an ITextureObject. */
        final Object forGame;
        /** The one that the graphics card has it by; 0 as long as it doesn't. */
        private int number;

        Picture(byte[] packed, Class<?> type) {
            this.packed = packed;
            forGame = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, this);
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                return method.getName().equals("equals") ? (Object) (proxy == args[0]) : method.invoke(this, args);
            }
            // It stays as it is when the game reads its packs, and nobody blurs it.
            return method.getReturnType() == int.class ? number() : null;
        }

        private int number() {
            if (number == 0) {
                try {
                    byte[] picture = new byte[side * side];
                    new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(packed))).readFully(picture);
                    int[] colors = new int[picture.length];
                    for (int i = 0; i < colors.length; i++) {
                        colors[i] = picture[i] << 24 | 0xFFFFFF;
                    }
                    Class<?> card = Names.type("old-card", forGame.getClass().getInterfaces()[0]);
                    number = (int) Members.call(card, "old-card.number");
                    Members.call(card, "old-card.room", number, side, side);
                    Members.call(card, "old-card.fill", number, colors, side, side);
                } catch (ReflectiveOperationException | IOException problem) {
                    log.warn("letters are missing", problem);
                }
            }
            return number;
        }

        void close() {
            if (number != 0) {
                try {
                    Members.call(Names.type("old-card", forGame.getClass().getInterfaces()[0]), "old-card.free", number);
                } catch (ReflectiveOperationException problem) {
                    log.warn("letters stay in memory", problem);
                }
                number = 0;
            }
        }
    }
}
