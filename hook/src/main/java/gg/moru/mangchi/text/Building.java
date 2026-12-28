package gg.moru.mangchi.text;

import java.util.ArrayList;
import java.util.List;

/** The texts that went into a {@code StringBuilder} until now. */
final class Building extends Origin {
    private final List<String> texts = new ArrayList<>(4);
    private final List<Integer> places = new ArrayList<>(4);

    private Building(StringBuilder builder) {
        super(builder, 0);
    }

    /** {@code text} was put at the end of {@code builder}. */
    static void add(StringBuilder builder, String text) {
        if (text == null || text.isEmpty() || depthAbove(text) == 0) {
            return;
        }
        Origin known = of(builder);
        Building building = known == null ? new Building(builder) : (Building) known;
        building.texts.add(text);
        building.places.add(builder.length() - text.length());
    }

    static String finish(StringBuilder builder) {
        String string = builder.toString();
        Building building = (Building) of(builder);
        if (building != null) {
            Built.of(string, building.texts, building.places);
        }
        return string;
    }

    @Override
    String translated(Language language, String string) {
        return null;
    }
}
