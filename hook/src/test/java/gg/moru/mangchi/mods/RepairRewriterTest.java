package gg.moru.mangchi.mods;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.text.Sources;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

class RepairRewriterTest {
    private static final String TOOLTIPS = "mcjty.lib.tooltips.";
    private static final String ICONS = "private final List<Map.Entry<String, Integer>> items; private final int perLine;"
            + " public ClientTooltipIcon(int perLine, Integer... numbers) { this.perLine = perLine; items = new ArrayList<>();"
            + "  for (Integer number : numbers) items.add(Map.entry(\"item\", number)); }"
            + " public int getHeight() { return Math.max(1, (items.size() / perLine) * 20); }"
            + " public String render(int x, int y) { String places = \"\"; int i = 0;"
            + "  for (Map.Entry<String, Integer> item : items) { int at = y + (Math.floorDiv(i, perLine) * 20) - 20;"
            + "   places += at + \" \"; i++; } return places + \"in \" + getHeight(); }";
    private static final String RENDER = "public List<String> onMakeTooltip(List<String> items) {"
            + " List<String> lines = new ArrayList<>(List.of(\"Filter\")); if (!items.isEmpty()) { lines.add(\"\"); } return lines; }";

    private final Set<String> off = new HashSet<>();
    private final RepairRewriter rewriter = new RepairRewriter(id -> !off.contains(id), StandIn.LOG);

    @BeforeEach
    void start() {
        Repairs.haveRoom = false;
    }

    private StandIn tooltips(String icons) {
        StandIn mcjty = new StandIn(rewriter, "java.util", "mcjty.lib.tooltips");
        mcjty.add(TOOLTIPS + "TooltipRender", RENDER);
        mcjty.add(TOOLTIPS + "ClientTooltipIcon", icons);
        return mcjty;
    }

    @Test
    void theItemsOfATooltipHaveRoom() {
        StandIn mcjty = tooltips(ICONS);
        assertEquals("[Filter]", mcjty.run("return new TooltipRender().onMakeTooltip(List.of(\"item\"));"));
        assertEquals("[Filter]", mcjty.run("return new TooltipRender().onMakeTooltip(List.of());"));
        assertEquals("100 100 120 in 40", mcjty.run("return new ClientTooltipIcon(2, -1, -2, -1).render(0, 100);"));
        // With a number below each.
        assertEquals("100 100 137 in 74", mcjty.run("return new ClientTooltipIcon(2, 0, -2, 4).render(0, 100);"));
        assertEquals("in 1", mcjty.run("return new ClientTooltipIcon(8).render(0, 100);"));
    }

    @Test
    void theyStayWhereAnotherVersionHasThem() {
        StandIn mcjty = tooltips(ICONS.replace("- 20", "- 18"));
        assertEquals("[Filter, ]", mcjty.run("return new TooltipRender().onMakeTooltip(List.of(\"item\"));"));
        assertEquals("82 in 20", mcjty.run("return new ClientTooltipIcon(1, 0).render(0, 100);"));
    }

    @Test
    void aRepairCanBeTurnedOff() {
        off.add("mcjtylib_icons");
        StandIn mcjty = tooltips(ICONS);
        assertEquals("[Filter, ]", mcjty.run("return new TooltipRender().onMakeTooltip(List.of(\"item\"));"));
        assertEquals("80 in 20", mcjty.run("return new ClientTooltipIcon(1, 0).render(0, 100);"));
    }

    @Test
    void aRepairRestsWhereModUiFixesIs() {
        Map<String, String> source = new HashMap<>();
        source.put(TOOLTIPS + "TooltipRender",
                "package mcjty.lib.tooltips; import java.util.*; public class TooltipRender { " + RENDER + " }");
        byte[] type = Sources.compile(17, source).get(TOOLTIPS + "TooltipRender");
        for (String mixin : new String[] {"another.mod.TooltipMixin", "moduifixes.mixin.mcjty.TooltipRenderMixin"}) {
            ClassNode node = new ClassNode();
            new ClassReader(type).accept(node, 0);
            AnnotationNode merged = new AnnotationNode("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;");
            merged.visit("mixin", mixin);
            node.methods.get(1).visibleAnnotations = Collections.singletonList(merged);
            assertEquals(mixin.startsWith("another"), rewriter.rewrite(node, of -> "mcjtylib"));
        }
    }

    @Test
    void aBlockInAListHasItsMod() {
        StandIn machines = new StandIn(rewriter, "java.util", "net.minecraft.network.chat");
        machines.add("net.minecraft.network.chat.Component", "protected String said;"
                + " public static MutableComponent literal(String text) { return new MutableComponent(text); }"
                + " public static MutableComponent translatable(String key) { return new MutableComponent(\"<\" + key + \">\"); }"
                + " public String toString() { return said; }");
        machines.add("net.minecraft.network.chat.MutableComponent extends Component",
                "MutableComponent(String said) { this.said = said; }"
                        + " public MutableComponent append(Component more) { said += more; return this; }");
        String util = "fr.frinn.custommachinery.common.util.";
        machines.add(util + "PartialBlockState", "private final String id; public PartialBlockState(String id) { this.id = id; }"
                + " public MutableComponent getName() { return Component.translatable(\"casing\"); }"
                + " public String toString() { return id + \"[facing=north]\"; }");
        machines.add(util + "Utils", "public static MutableComponent blockIngredientName(List<PartialBlockState> blocks) {"
                + " MutableComponent all = Component.literal(\"\"); for (PartialBlockState block : blocks) {"
                + "  if (block != null) all.append(block.getName()); else all.append(Component.literal(\"none\"));"
                + "  all.append(Component.translatable(\"or\")); } return all; }");
        machines.add("net.neoforged.fml.ModList", "public static ModList get() { return new ModList(); }"
                + " public Optional<Mod> getModContainerById(String id) {"
                + "  return id.equals(\"mekanism\") ? Optional.of(new Mod()) : Optional.empty(); }"
                + " public static class Mod { public Mod getModInfo() { return this; }"
                + "  public String getDisplayName() { return \"Mekanism\"; } }");
        assertEquals("<casing> §7(Mekanism)<or><casing> §7(Minecraft)<or><casing> §7(other)<or>none<or>", machines.run(
                "return " + util + "Utils.blockIngredientName(Arrays.asList(" + block("mekanism:casing")
                        + block("minecraft:casing") + block("other:casing") + "null));"));
    }

    private static String block(String id) {
        return "new fr.frinn.custommachinery.common.util.PartialBlockState(\"" + id + "\"), ";
    }

    @Test
    void aClickOnAGaugeIsForJei() {
        StandIn mekanism = new StandIn(rewriter, "java.util", "mekanism.client.gui.element");
        mekanism.add("mekanism.client.gui.element.GuiElement", "public static String clicked = \"\";"
                + " public boolean mouseClicked(double x, double y, int button) { clicked += button; return true; }"
                + " public boolean mouseReleased(double x, double y, int button) { clicked += \"r\" + button; return true; }");
        mekanism.add("mekanism.client.gui.element.gauge.GuiTankGauge extends GuiElement", "");
        mekanism.add("mekanism.client.recipe_viewer.jei.MekJeiWidget", "private final GuiElement element;"
                + " public MekJeiWidget(GuiElement element) { this.element = element; }"
                + " public boolean mouseClicked(double x, double y, int b) { x += 1; return element.mouseClicked(x, y, b); }"
                + " public boolean mouseReleased(double x, double y, int b) { return element.mouseReleased(x, y, b); }");
        assertEquals("false, true, true, r12", mekanism.run(
                "var gauge = new mekanism.client.recipe_viewer.jei.MekJeiWidget("
                        + "  new mekanism.client.gui.element.gauge.GuiTankGauge() {});"
                        + "var button = new mekanism.client.recipe_viewer.jei.MekJeiWidget(new GuiElement());"
                        + "return gauge.mouseClicked(1, 2, 0) + \", \" + gauge.mouseReleased(1, 2, 1) + \", \""
                        + " + button.mouseClicked(1, 2, 2) + \", \" + GuiElement.clicked;"));
    }
}
