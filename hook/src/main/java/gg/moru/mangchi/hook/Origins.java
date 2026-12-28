package gg.moru.mangchi.hook;

/** Tells whose a class is. */
public interface Origins {
    /**
     * @param type a class's internal name: {@code com/simibubi/create/Create}. For code a mixin brought into
     *     another class, the mixin's own name, which {@code @MixinMerged} keeps
     * @return the id of the mod it came with, or null for the game, the loader and plain libraries
     */
    String modOf(String type);
}
