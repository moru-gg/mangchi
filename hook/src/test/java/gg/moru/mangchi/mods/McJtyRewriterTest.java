package gg.moru.mangchi.mods;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.hook.ClassRewriter;
import java.nio.file.Paths;
import java.util.Collections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class McJtyRewriterTest {
    private static final String GUI = "mcjty.lib.gui.";
    private static final ClassRewriter REWRITER =
            McJtyRewriter.start(new Game(Loader.NEOFORGE, "1.21.1", Paths.get("."), StandIn.LOG));

    private StandIn xnet;

    @BeforeEach
    void start() {
        StandIn.warnings();
        xnet = with("WindowTools");
    }

    private static StandIn with(String reader) {
        StandIn xnet = new StandIn(REWRITER, "java.util", "java.util.function", "gg.moru.mangchi.text", "mcjty.lib.gui");
        xnet.add(GUI + "ResourceLocation", "public String toString() { return \"xnet:gui/router.gui\"; }");
        xnet.add(GUI + "GuiCommand", "private final String id;"
                + " private final List<Object> parameters = new ArrayList<>(); private final List<GuiCommand> inner;"
                + " public GuiCommand(String id, List<?> parameters, GuiCommand... inner) {"
                + "  this.id = id; this.parameters.addAll(parameters); this.inner = Arrays.asList(inner); }"
                + " public String getId() { return id; } public List<Object> getParameters() { return parameters; }"
                + " public List<GuiCommand> getGuiCommands() { return inner; }");
        xnet.add(GUI + reader, "public static GuiCommand file;"
                + " public static void parseAndHandleClient(ResourceLocation at, Consumer<GuiCommand> reader) {"
                + "  reader.accept(file); }");
        xnet.add(GUI + "Window", "public String label; private List<String> tooltips;"
                + " public Window() { " + reader + ".parseAndHandleClient(new ResourceLocation(), window -> {"
                + "  GuiCommand button = window.getGuiCommands().get(0); label = (String) button.getParameters().get(1);"
                + "  tooltips = (List) button.getGuiCommands().get(0).getParameters(); }); }"
                + " public List<String> getTooltips() { return label.isEmpty() ? null : tooltips; }");
        return xnet;
    }

    private static String open(StandIn xnet, String reader, String label, String... tooltip) {
        return reader + ".file = new GuiCommand(\"window\", List.of(256, true), new GuiCommand(\"button\","
                + " List.of(\"apply\", \"" + label + "\"), new GuiCommand(\"tooltips\","
                + " List.of(\"" + String.join("\", \"", tooltip) + "\")))); Window window = new Window();";
    }

    private String tooltip(String... lines) {
        return xnet.run(open(xnet, "WindowTools", "Apply", lines) + "return window.getTooltips();");
    }

    @AfterEach
    void nothingWentWrong() {
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    @ParameterizedTest
    @ValueSource(strings = {"GuiParserClientTools", "WindowTools"})
    void aScreenSaysWhatItsFileSaysInTheLanguage(String reader) {
        StandIn.speakAs("xnet", "Near Channels", "가까운 채널");
        assertEquals("가까운 채널, true", with(reader).run(open(xnet, reader, "Near Channels", "x")
                + "return Drawn.text(window.label) + \", \" + window.label.equals(\"Near Channels\");"));
    }

    @Test
    void aTooltipInLinesIsOneSentence() {
        StandIn.speakAs("xnet",
                "Press to wind the\nspring of the clock", "눌러서 시계의 태엽 감기",
                "Turns until", "남은 횟수:",
                "It has\ntwo lines", "이것은\n이제\n셋이에요",
                "In a file\nof 1.12", "1.12의\\n파일");
        assertEquals("[눌러서 시계의 태엽 감기]", tooltip("Press to wind the", "spring of the clock"));
        assertEquals("[이것은, 이제, 셋이에요]", tooltip("It has", "two lines"));
        assertEquals("[1.12의, 파일]", tooltip("In a file", "of 1.12"));
        assertEquals("[남은 횟수:, 눌러서 시계의 태엽 감기, 5 ticks]",
                tooltip("Turns until", "Press to wind the", "spring of the clock", "5 ticks"));
        assertEquals("[Nobody has, translated this]", tooltip("Nobody has", "translated this"));
        assertEquals("null", xnet.run(open(xnet, "WindowTools", "", "x") + "return window.getTooltips();"));
    }

    /** Some are one text in the code, and McJtyLib makes the lines of it. */
    @Test
    void aTooltipThatWasCutApartIsOneSentenceToo() {
        StandIn.speakAs("xnet", "Lamp mode:\nDimmed", "등불 모드:\n어둡게");
        String cut = "return gg.moru.mangchi.mods.McJtyText.tooltip(Arrays.asList(\"%s\".split(\";\")));";
        assertEquals("[등불 모드:, 어둡게]", xnet.run(cut.replace("%s", "Lamp mode:;Dimmed")));
        assertEquals("[Iron ore, Lamp mode:]", xnet.run(cut.replace("%s", "Iron ore;Lamp mode:")));
    }

    /** An {@code @} McJtyLib does not know ends the game. */
    @Test
    void aTooltipKeepsItsPictures() {
        StandIn.speakAs("xnet",
                "Needs @0 and @1", "@1, @0 필요", "Costs @0", "비용: 0", "Mail", "골뱅이@", "Both @@", "둘 @@");
        assertEquals("[@1, @0 필요]", tooltip("Needs @0 and @1"));
        assertEquals("[Costs @0]", tooltip("Costs @0"));
        assertEquals("[Mail]", tooltip("Mail"));
        assertEquals("[둘 @@]", tooltip("Both @@"));
    }

    /** What a field is filled with somebody goes on typing in. */
    @Test
    void aFieldSaysWhatIsInIt() {
        xnet.add(GUI + "widgets.TextField",
                "private String text; public TextField text(String text) { this.text = text; return this; }"
                        + " public String getText() { return text; }");
        StandIn.speakAs("mod", "Channel", "채널");
        assertEquals("Channel", xnet.run("return Drawn.text(new mcjty.lib.gui.widgets.TextField()"
                + ".text(Written.of(\"mod\", \"Channel\")).getText());"));
    }

    /** Nobody has seen the next version yet. */
    @Test
    void aScreenMadeInAnotherWayStaysAsItIs() {
        StandIn.speakAs("xnet", "Apply", "적용");
        xnet.add(GUI + "WindowTools", "public static GuiCommand file;"
                + " public static void parseAndHandleClient(ResourceLocation at, Consumer<GuiCommand> reader, int... more) {"
                + "  reader.accept(file); }");
        assertEquals("Apply", xnet.run(open(xnet, "WindowTools", "Apply", "x") + "return Drawn.text(window.label);"));
        assertEquals(1, StandIn.warnings().size());
    }
}
