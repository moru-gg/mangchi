package gg.moru.mangchi.scan;

import net.minecraft.network.chat.Component;

/** A mod with texts in its code. */
final class Kiln {
    private Kiln() {}

    static Component refuse(boolean isClay) {
        return Component.literal(isClay ? "Only dry clay can be fired" : "minecraft:clay_ball");
    }

    static Component help() {
        return Component.literal("📖 Guide");
    }
}
