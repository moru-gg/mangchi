package gg.moru.mangchi.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DictionaryTest {
    private final Map<String, String> english = new HashMap<>();
    private final Map<String, String> korean = new HashMap<>();

    private void row(String key, String english, String korean) {
        this.english.put(key, english);
        this.korean.put(key, korean);
    }

    private String of(String name) {
        return Dictionary.of(english, korean::get).english(name);
    }

    @Test
    void aNameIsKnownByWhatTheGameShows() {
        row("item.diamond", "Diamond", "다이아몬드");
        row("item.sword", "Diamond Sword", "다이아몬드 검");
        row("item.new", "Ruby", null);
        row("item.potion", "§cHP Potion", "HP 물약");
        assertEquals("diamond", of("다이아몬드"));
        assertEquals("diamondsword", of("다이아몬드 검"));
        assertEquals("hppotion", of("HP 물약"));
        assertEquals("hppotion", of("hp 물약"), "as many write it before they compare it");
        assertNull(of("Ruby"), "that is its name already");
        assertNull(of("엑스칼리버"), "somebody has named it");
    }

    @Test
    void twoThingsMayHaveOneName() {
        row("item.trunk", "Trunk", "상자");
        row("item.chest", "Chest", "상자");
        row("item.box", "Chest", "상자");
        String[] both = of("상자").split("\n");
        assertEquals(2, both.length);
        assertEquals(new HashSet<>(Arrays.asList("chest", "trunk")), new HashSet<>(Arrays.asList(both)));
    }

    @Test
    void aNameIsPutTogetherOutOfOthers() {
        row("material.iron", "Iron", "철");
        row("block.slab", "%s Slab", "%s 반 블록");
        row("block.of", "%2$s of %1$s Ore", "%1$s 광석으로 만든 %2$s 묶음");
        row("item.sword", "Sword", "검");
        assertEquals("ironslab", of("철 반 블록"));
        assertEquals("swordofironore", of("철 광석으로 만든 검 묶음"));
        assertNull(of("모르는 것 하나"));
    }
}
