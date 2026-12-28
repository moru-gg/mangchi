package gg.moru.mangchi.mods;

import gg.moru.mangchi.core.SourceHash;
import gg.moru.mangchi.text.GameLanguage;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Refined Types has the names of what it stores in its language files, and shows those in its code instead. A
 * translation of the one is good for the other.
 */
public final class RefinedTypes {
    private static final String NAMES = "misc.refinedtypes.resource_type.";

    private RefinedTypes() {}

    public static void start() {
        GameLanguage.whenRead(RefinedTypes::named);
    }

    static Map<?, ?> named(Map<?, ?> rows) {
        Map<Object, Object> more = null;
        for (String name : new String[] {"Soul", "Source"}) {
            String shown = "moru.refinedtypes." + SourceHash.hex(name);
            Object translation = rows.get(NAMES + name.toLowerCase(Locale.ROOT));
            if (translation != null && !rows.containsKey(shown)) {
                more = more == null ? new HashMap<>(rows) : more;
                more.put(shown, translation);
            }
        }
        return more == null ? rows : more;
    }
}
