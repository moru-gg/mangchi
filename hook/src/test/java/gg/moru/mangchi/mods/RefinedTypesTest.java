package gg.moru.mangchi.mods;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.core.SourceHash;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RefinedTypesTest {
    @Test
    void aNameInTheCodeIsTheOneInTheLanguageFile() {
        String soul = "moru.refinedtypes." + SourceHash.hex("Soul");
        Map<Object, Object> rows = new HashMap<>();
        rows.put("misc.refinedtypes.resource_type.soul", "영혼");
        assertEquals("영혼", RefinedTypes.named(rows).get(soul));
        rows.put(soul, "소울");
        assertEquals("소울", RefinedTypes.named(rows).get(soul));
        assertEquals(new HashMap<>(), RefinedTypes.named(new HashMap<>()));
    }
}
