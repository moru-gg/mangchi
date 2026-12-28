package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.core.About;
import gg.moru.mangchi.core.Pack;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.font.GameFonts;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.picture.GameTextures;
import gg.moru.mangchi.text.GameLanguage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;

/** Our pack as one of the game's until 1.12, whose languages are files of lines. */
public final class OldPack implements InvocationHandler {
    private static final String LANGUAGE = ".lang";
    private static final String FORGE = "forge:lang/";
    /** What the game puts {@code %s} for in every file but those that say how they are written, as ours do. */
    private static final Pattern NUMBER = Pattern.compile("%(\\d+\\$)?[\\d.]*[df]");
    private static volatile Supply supply;

    private final Supply translations;
    /**
     * Those of all the others too. The game asks only once for what a pack may have a file, and a mod that has no
     * translation now may get one while the game runs.
     */
    private final Set<Object> namespaces = new HashSet<>();

    private OldPack(Supply translations) {
        this.translations = translations;
        namespaces.add(About.ID);
    }

    static void from(Supply translations) {
        supply = translations;
    }

    /**
     * Called by the game with the packs it is about to read, the last of them on top.
     *
     * @return the same with ours above the game and the mods, and below what the person has put on top
     */
    public static List<Object> among(List<Object> packs) {
        Supply translations = supply;
        if (packs.isEmpty()) {
            return packs;
        }
        GameTextures.forget();
        GameFonts.readingAtOnce();
        try {
            translations.await();
            Class<?> type = Names.type("old-pack", packs.get(0));
            OldPack ours = new OldPack(translations);
            Method namespaces = Members.method(type, "old-pack.namespaces");
            for (Object other : packs) {
                ours.namespaces.addAll((Set<?>) namespaces.invoke(other));
            }
            Pack pack = translations.getPack();
            if (pack != null) {
                ours.namespaces.addAll(pack.getNamespaces());
            }
            Object game = GameLanguage.game();
            List<?> ofGame = (List<?>) Members.field(game.getClass(), "game.packs").get(game);
            int place = 0;
            while (place < packs.size() && ofGame.contains(packs.get(place))) {
                place++;
            }
            List<Object> all = new ArrayList<>(packs);
            all.add(place, Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, ours));
            return all;
        } catch (Throwable problem) {
            translations.getLog().warn("the game does not take our pack", problem);
            return packs;
        }
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        Class<?> result = method.getReturnType();
        if (method.getDeclaringClass() == Object.class) {
            return result == boolean.class ? proxy == args[0] : result == int.class ? (Object) System.identityHashCode(proxy) : About.ID;
        }
        if (result == boolean.class) {
            Pack pack = translations.getPack();
            String file = args[0].toString();
            return pack != null && pack.has(path(file)) || ofForge(file) != null;
        }
        if (result == InputStream.class) {
            return open(args[0].toString());
        }
        // It has no picture, and nothing to say about itself.
        return result == Set.class ? namespaces : result == String.class ? About.ID : null;
    }

    /**
     * This Forge speaks nothing but English, on the first screen already. It belongs to no modpack, so its lines come
     * with us and not from where those of the mods are.
     */
    private static InputStream ofForge(String location) {
        return location.startsWith(FORGE) ? OldPack.class.getResourceAsStream("/gg/moru/mangchi/forge/" + location.substring(FORGE.length())) : null;
    }

    /** {@code create:lang/ko_kr.lang} is {@code assets/create/lang/ko_kr.json}. */
    private static String path(String location) {
        int colon = location.indexOf(':');
        String path = "assets/" + location.substring(0, colon) + "/" + location.substring(colon + 1);
        return path.endsWith(LANGUAGE) ? path.substring(0, path.length() - LANGUAGE.length()) + ".json" : path;
    }

    private InputStream open(String location) throws IOException {
        Pack pack = translations.getPack();
        String path = path(location);
        if (pack == null || !pack.has(path)) {
            InputStream ofForge = ofForge(location);
            if (ofForge == null) {
                throw new FileNotFoundException(location);
            }
            return ofForge;
        }
        return location.endsWith(LANGUAGE) ? lang(pack.lines(path)) : pack.open(path);
    }

    /** Forge reads the file as {@link Properties} when it begins like this, so a text may have more than one line. */
    static InputStream lang(Map<String, String> lines) throws IOException {
        Properties all = new Properties();
        for (Map.Entry<String, String> line : lines.entrySet()) {
            // A mod fills in the texts of its code itself, and has its reasons for how.
            boolean isInCode = line.getKey().startsWith("moru.");
            all.put(line.getKey(), isInCode ? line.getValue() : NUMBER.matcher(line.getValue()).replaceAll("%$1s"));
        }
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        all.store(new OutputStreamWriter(file, StandardCharsets.UTF_8), "PARSE_ESCAPES");
        return new ByteArrayInputStream(file.toByteArray());
    }
}
