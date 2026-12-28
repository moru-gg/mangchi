package gg.moru.mangchi.modpack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import java.util.Collections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ConfigRewriterTest {
    @AfterEach
    void nothingWentWrong() {
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    @Test
    void theWheelOfKeyFlowShowsNamesOfTheModpack() {
        String mod = "io.github.hxtomi.keyflow.";
        StandIn keyflow = new StandIn(new ConfigRewriter(), mod + "profile", mod + "index", mod + "ui");
        keyflow.add(mod + "profile.ProfileManager", "public String displayName(String id, String other) { return id.equals(\"map\") ? \"Map\" : other; }");
        keyflow.add(mod + "index.ActionIndex", "public static String title(String id) { return new ProfileManager().displayName(id, \"조작\"); }");
        keyflow.add(mod + "ui.PackActionEditorScreen", "public static String field(String id) { return new ProfileManager().displayName(id, \"\"); }");
        StandIn.speak("Map", "지도");
        assertEquals("지도, 조작, Map", keyflow.run(
                "return ActionIndex.title(\"map\") + \", \" + ActionIndex.title(\"jump\") + \", \" + PackActionEditorScreen.field(\"map\");"));
    }

    @Test
    void theTabsOfChatPlusAreAsWideAsTheirNames() {
        String mod = "com.ebicep.chatplus.features.";
        StandIn chatplus = new StandIn(new ConfigRewriter(), mod + "chattabs", mod + "chatwindows");
        chatplus.add(mod + "chattabs.ChatTab", "private final String name; public ChatTab(String name) { this.name = name; }"
                + "public String getName() { return name; } public int getWidth() { return getName().length(); }");
        chatplus.add(mod + "chatwindows.TabSettings", "public static String draw(ChatTab tab) { return tab.getName() + \" \" + tab.getWidth(); }");
        StandIn.speak("Loot", "얻은 전리품");
        assertEquals("얻은 전리품 6", chatplus.run("return TabSettings.draw(new ChatTab(\"Loot\"));"));
        assertEquals("Loot", chatplus.run("return new ChatTab(\"Loot\").getName();"));
    }

    @Test
    void theRewardsOfBountifulAreTranslatedOnTheScreenAndNotInTheSave() {
        String mod = "io.ejekta.bountiful.bounty";
        StandIn bountiful = new StandIn(new ConfigRewriter(), mod);
        bountiful.add(mod + ".BountyDataEntry", "private final String name; public BountyDataEntry(String name) { this.name = name; }"
                + "public String getName() { return name; } public String save() { return name; }");
        StandIn.speak("Hunting Experience+", "사냥 경험치+");
        assertEquals("사냥 경험치+, Hunting Experience+", bountiful.run(
                "var reward = new BountyDataEntry(\"Hunting Experience+\"); return reward.getName() + \", \" + reward.save();"));
    }

    @Test
    void theGroupsOfReiHaveNamesInItsListAndWhatIsWrittenInItsEditor() {
        String mod = "me.shedaniel.rei.impl.";
        String config = mod + "client.config.collapsible";
        String list = mod + "common.entry.type.collapsed";
        String screens = mod + "client.gui.screen.collapsible";
        StandIn rei = new StandIn(new ConfigRewriter(), config, list, screens);
        rei.add(config + ".CollapsibleConfigManager", "public static class CustomGroup { public String name; public CustomGroup(String name) { this.name = name; } }");
        String shows = "public static String of(CollapsibleConfigManager.CustomGroup group) { return \"[\" + group.name + \"]\"; }";
        rei.add(list + ".CollapsibleEntryRegistryImpl", shows);
        rei.add(screens + ".CollapsibleEntriesScreen", shows);
        rei.add(screens + ".CustomCollapsibleEntrySelectionScreen", shows);
        StandIn.speak("Glass Panes", "유리판");
        assertEquals("[유리판][유리판][Glass Panes]", rei.run("var group = new CollapsibleConfigManager.CustomGroup(\"Glass Panes\");"
                + "return CollapsibleEntryRegistryImpl.of(group) + CollapsibleEntriesScreen.of(group) + CustomCollapsibleEntrySelectionScreen.of(group);"));
    }
}
