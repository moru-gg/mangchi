package gg.moru.mangchi.modpack;

import gg.moru.mangchi.core.SourceHash;
import gg.moru.mangchi.text.GameLanguage;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The names scripts give to items and blocks. KubeJS makes an English language file of them while the game
 * starts, so it is only there that a key and its English come together.
 */
public final class ScriptNames {
    private static final Map<String, String> ENGLISH = new ConcurrentHashMap<>();

    private ScriptNames() {}

    /** Called by KubeJS for each row of a language file it makes. */
    public static void given(String language, String key, String name) {
        if ("en_us".equals(language) && key != null && name != null) {
            ENGLISH.put(key, name);
        }
    }

    /** The same until 1.16, where it only ever writes English. */
    public static void given(String key, String name) {
        given("en_us", key, name);
    }

    /** The rows of a language, with the translations of those names where it has English for them. */
    static Map<?, ?> translated(Map<?, ?> rows) {
        if (!GameLanguage.isShown(rows)) {
            return rows;
        }
        Map<Object, Object> more = null;
        for (Map.Entry<String, String> name : ENGLISH.entrySet()) {
            if (name.getValue().equals(rows.get(name.getKey()))) {
                Object translation = rows.get("moru.shown." + SourceHash.hex(name.getValue()));
                if (translation != null) {
                    more = more == null ? new HashMap<>(rows) : more;
                    more.put(name.getKey(), translation);
                }
            }
        }
        return more == null ? rows : more;
    }
}
