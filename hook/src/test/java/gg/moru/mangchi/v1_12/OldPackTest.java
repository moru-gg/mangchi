package gg.moru.mangchi.v1_12;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.pack.OneMod;
import gg.moru.mangchi.text.GameLanguage;
import java.nio.file.Path;
import java.util.Collections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Our pack among those of 1.12.2, which asks each what it may have files for and nobody for anything else. */
class OldPackTest {
    private static final String CLIENT = "net.minecraft.client";

    @TempDir
    Path folder;

    private OneMod mod;

    @AfterEach
    void asEverywhereElse() throws InterruptedException {
        StandIn.likeMojang("1.20.1");
        assertEquals(Collections.emptyList(), StandIn.warnings());
        mod.close();
    }

    /** World Book has all its texts in its code, and so nothing in its jar that the game would call a folder. */
    @Test
    void namesAModThatHasNoFolderItself() throws Exception {
        StandIn.likeForge("1.12.2");
        StandIn game = new StandIn(new OldPacks(), CLIENT, CLIENT + ".resources");
        game.addInterface(CLIENT + ".resources.IResourcePack", "java.util.Set<String> func_110587_b();");
        game.add(CLIENT + ".resources.SimpleReloadableResourceManager", "public final java.util.Set<String> names = new java.util.TreeSet<>();"
                + "public void func_110541_a(java.util.List<IResourcePack> packs) { for (IResourcePack pack : packs) names.addAll(pack.func_110587_b()); }");
        game.add(CLIENT + ".Minecraft implements java.util.concurrent.Executor", "public static final Minecraft ONLY = new Minecraft();"
                + "public void execute(Runnable task) { task.run(); }"
                + "public java.util.List<IResourcePack> field_110449_ao = java.util.Collections.singletonList(() -> java.util.Collections.singleton(\"minecraft\"));");
        game.run("return null;");
        GameLanguage.running(game.loadClass(CLIENT + ".Minecraft").getField("ONLY").get(null));
        mod = new OneMod(folder, "1.12.2", "worldbook", "mcmod.info", "[{\"modid\":\"worldbook\",\"name\":\"World Book\"}]",
                "moru.worldbook.76bfc1a89851ad73", "검색:");
        OldPack.from(mod.translations);
        assertEquals("[mangchi, mangchi-off, minecraft, worldbook]", game.run("SimpleReloadableResourceManager packs = new SimpleReloadableResourceManager();"
                + "packs.func_110541_a(Minecraft.ONLY.field_110449_ao); return packs.names;"));
    }
}
