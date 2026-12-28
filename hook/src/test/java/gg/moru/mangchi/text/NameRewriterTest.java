package gg.moru.mangchi.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.NameStyle;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Origins;
import java.util.Collections;
import java.util.concurrent.Executor;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;

/** The game in Korean, with its components, tooltips and screens as far as names go through them. */
class NameRewriterTest {
    private static final String CHAT = "net.minecraft.network.chat.";
    private static final String GUI = "net.minecraft.client.gui.";

    /** @param isOld as before 1.19: a component is its key itself, screens have the tooltips, and only their caller knows when one is drawn */
    private static StandIn game(boolean isOld) throws Exception {
        StandIn.likeMojang(isOld ? "1.18.2" : "1.20.1");
        ClassRewriter names = new NameRewriter();
        ClassRewriter items = new ItemRewriter();
        StandIn game = new StandIn(new ClassRewriter() {
            @Override
            public boolean wants(String type, byte[] bytes) {
                return names.wants(type, bytes) || items.wants(type, bytes);
            }

            @Override
            public boolean rewrite(ClassNode node, Origins origins) {
                return names.rewrite(node, origins) | items.rewrite(node, origins);
            }
        }, "net.minecraft", "net.minecraft.locale", "net.minecraft.util", "net.minecraft.network.chat", "net.minecraft.world.item",
                "net.minecraft.client.gui", "net.minecraft.client.gui.screens", "net.minecraft.client.renderer",
                "net.minecraft.client.resources.language", "java.util", "java.util.function");
        game.add("net.minecraft.locale.Language implements Function<String, String>", "public static Language now = new Language(true);"
                + "final boolean isKorean; public Language(boolean isKorean) { this.isKorean = isKorean; }"
                + "public static Language getInstance() { return now; }"
                + "public String apply(String key) { switch (key) {"
                + " case \"item.x.diamond\": return isKorean ? \"다이아몬드\" : \"Diamond\";"
                + " case \"item.x.tnt\": return \"TNT\";"
                + " case \"item.x.diamond.tooltip\": return isKorean ? \"단단해요\" : \"It is hard\";"
                + " case \"item.x.pack\": return isKorean ? \"{0}개\" : \"Pack of {0}\";"
                + " case \"of\": return isKorean ? \"%s의 것\" : \"What belongs to %s\";"
                + " default: return null; } }");
        game.add("net.minecraft.client.resources.language.ClientLanguage", "public static Language loadFrom(Object files, List<String> codes, boolean rightToLeft) {"
                + " return new Language(codes.size() > 1); }");
        game.add("net.minecraft.client.resources.language.I18n", "public static String get(String key, Object... values) {"
                + " String row = Language.getInstance().apply(key); return row == null ? key : String.format(row, values); }");
        game.add("net.minecraft.util.FormattedCharSequence", "final String text; public FormattedCharSequence(String text) { this.text = text; }"
                + "public String toString() { return text; }");
        game.add(GUI + "Font", "");
        game.add("net.minecraft.ChatFormatting", "public static ChatFormatting getByCode(char code) { return new ChatFormatting(); }");
        // Forge deals with every row, and with none that it finds nothing wrong with.
        game.add("net.minecraftforge.server.command.Values", "public static int handle("
                + (isOld ? "TranslatableComponent" : "net.minecraft.network.chat.contents.TranslatableContents")
                + " of, Consumer<Object> part, Object[] values, String row) { if (row.contains(\"%s\")) return 0;"
                + " part.accept(new String(row.replace(\"{0}\", \"3\"))); return row.length(); }");
        String text = "public String said(Function<String, String> each) { StringBuilder all = new StringBuilder();"
                + " for (Object part : parts()) all.append(part instanceof Component ? ((Component) part).said(each) : each.apply((String) part)); return all.toString(); }";
        String contents = "final String key; final Object[] values; Language takenFrom; List<Object> parts = new ArrayList<>();"
                + "%s(String key, Object... values) { this.key = key; this.values = values; }"
                + "public String getKey() { return key; } public Object[] getArgs() { return values; }"
                + "public List<Object> parts() { Language now = Language.getInstance(); if (now != takenFrom) { takenFrom = now; parts = new ArrayList<>();"
                + " String row = now.apply(key); decomposeTemplate(row == null ? key : row, parts::add); } return parts; }"
                + "private void decomposeTemplate(String row, Consumer<Object> part) {"
                + " if (net.minecraftforge.server.command.Values.handle(this, part, values, row) > 0) return; int at = row.indexOf(\"%%s\");"
                + " if (at < 0) { part.accept(row.substring(0)); return; }"
                + " part.accept(row.substring(0, at)); part.accept(values[0]); part.accept(row.substring(at + 2)); }";
        // As the game's own classes ask for what they draw, once TextInCode has seen them.
        String kept = "private FormattedCharSequence line; private Language madeIn;"
                + "public FormattedCharSequence getVisualOrderText() { Language now = Language.getInstance();"
                + " if (madeIn != now) { line = new FormattedCharSequence(said(gg.moru.mangchi.text.Drawn::text)); madeIn = now; } return line; }"
                + "public String getString() { return said(part -> part); } public List<Component> getSiblings() { return Collections.emptyList(); }";
        String component = "public abstract FormattedCharSequence getVisualOrderText(); public abstract String getString();"
                + "public abstract List<Component> getSiblings(); public abstract String said(Function<String, String> each);";
        if (isOld) {
            game.add(CHAT + "Component", component.replace("abstract", "").replaceAll("\\(([^()]*)\\);", "($1) { return null; }"));
            game.add(CHAT + "BaseComponent extends Component", kept + text + "List<?> parts() { return Collections.emptyList(); }");
            game.add(CHAT + "TranslatableComponent extends BaseComponent", String.format(contents, "public TranslatableComponent"));
            game.add(CHAT + "TextComponent extends BaseComponent", "public TextComponent(String text) {}"
                    + "public TextComponent withStyle(ChatFormatting format) { return this; }");
            game.add(GUI + "screens.Screen", tooltips() + "public String seen, laid; public Component title, tip; public boolean isMods;"
                    + "public final void init(Object game, int width, int height) { init(); } protected void init() {}"
                    + "public void render(Object pose, int x, int y, float partial) {}");
            game.add(GUI + "screens.ChestScreen extends Screen", "protected void init() { laid = \"\" + title.getVisualOrderText(); } public void render(Object pose, int x, int y, float partial) { " + drawing("this") + " }");
            game.add("net.minecraft.client.renderer.GameRenderer", "public String frame(Component hud, Screen screen) {"
                    + " String all = \"\" + hud.getVisualOrderText(); if (screen != null) { screen.render(null, 1, 2, 0f); all += \" | \" + screen.seen; }"
                    + " gg.moru.mangchi.screen.Entrance.last(this); return all; }");
        } else {
            game.add(CHAT + "Component", component.replace("abstract", "").replaceAll("\\(([^()]*)\\);", "($1) { return null; }")
                    + "public Object getContents() { return null; } public static MutableComponent literal(String text) { return null; }");
            game.add(CHAT + "contents.TranslatableContents", String.format(contents, "public TranslatableContents"));
            game.add(CHAT + "MutableComponent extends Component", kept + text
                    + "final net.minecraft.network.chat.contents.TranslatableContents contents; public Object getContents() { return contents; }"
                    + "public MutableComponent(String key, Object... values) { contents = new net.minecraft.network.chat.contents.TranslatableContents(key, values); }"
                    + "List<Object> parts() { return contents.parts(); } public MutableComponent withStyle(ChatFormatting format) { return this; }");
            game.add(GUI + "GuiGraphics", tooltips());
            game.add(GUI + "screens.Screen", "public String seen, laid; public Component title, tip; public boolean isMods;"
                    + "public final void init(Object game, int width, int height) { init(); } protected void init() {}"
                    + "public void renderWithTooltip(GuiGraphics graphics, int x, int y, float partial) { render(graphics); }"
                    + "public void render(GuiGraphics graphics) {}");
            game.add(GUI + "screens.ChestScreen extends Screen", "protected void init() { laid = \"\" + title.getVisualOrderText(); } public void render(GuiGraphics graphics) { " + drawing("graphics") + " }");
            game.add("net.minecraft.client.renderer.GameRenderer", "public String frame(Component hud, Screen screen) {"
                    + " String all = \"\" + hud.getVisualOrderText(); if (screen != null) { screen.renderWithTooltip(new GuiGraphics(), 1, 2, 0f); all += \" | \" + screen.seen; }"
                    + " gg.moru.mangchi.screen.Entrance.last(this); return all; }");
        }
        game.add("net.minecraft.world.item.ItemStack", "private final Component name; public ItemStack(Component name) { this.name = name; }"
                + "public List<Component> getTooltipLines(Object player, Object flag) { return Arrays.asList(name); }");
        return game;
    }

    /** One that takes a line, and calls the one that takes all; which is all that anybody knows of them. */
    private static String tooltips() {
        return "public void renderTooltip(Object font, Component line, int x, int y) {"
                + " renderTooltip(font, Arrays.asList(line.getVisualOrderText()), x, y); }"
                + "public void renderTooltip(Object font, List<FormattedCharSequence> lines, int x, int y) { said += lines; } public String said = \"\";"
                + "public void renderComponentTooltip(Object font, List<Component> lines, int x, int y) {"
                + " List<FormattedCharSequence> all = new ArrayList<>(); for (Component line : lines) all.add(line.getVisualOrderText()); renderTooltip(font, all, x, y); }";
    }

    /** A title, a tooltip, the title once more; or an item's lines as a mod draws them in its own way. */
    private static String drawing(String tooltips) {
        return "seen = \"\"; if (isMods) { for (Component line : new ItemStack(tip).getTooltipLines(null, null)) seen += line.getVisualOrderText(); return; }"
                + tooltips + ".said = \"\"; seen += title.getVisualOrderText(); if (tip != null) { " + tooltips + ".renderComponentTooltip(null, Arrays.asList(tip), 1, 2); "
                + tooltips + ".renderTooltip(null, tip, 1, 2); } seen += \" \" + " + tooltips + ".said + \" \" + title.getVisualOrderText();";
    }

    private static String component(boolean isOld, String rest) {
        return "new " + (isOld ? "TranslatableComponent" : "MutableComponent") + "(" + rest + ")";
    }

    private static String frame(StandIn game, String hud, String title, String tip, boolean isMods) {
        return game.run("Component hud = " + hud + "; Screen screen = " + (title == null ? "null" : "new ChestScreen()") + ";"
                + (title == null ? "" : "screen.title = " + title + "; screen.tip = " + tip + "; screen.isMods = " + isMods + ";")
                + "return new GameRenderer().frame(hud, screen);");
    }

    private void begin(StandIn game) throws Exception {
        game.run("return null;");
        GameLanguage.running((Executor) Runnable::run);
        EnglishNamesTest.read(game);
        assertEquals("Diamond", English.text("item.x.diamond"));
        GameLanguage.use(game.loadClass("net.minecraft.locale.Language").getMethod("getInstance").invoke(null));
    }

    private void names(boolean isOld) throws Exception {
        StandIn game = game(isOld);
        EnglishNames.show(NameStyle.BESIDE, StandIn.LOG);
        String diamond = component(isOld, "\"item.x.diamond\"");
        begin(game);
        assertEquals("다이아몬드 (Diamond)", frame(game, diamond, null, null, false));
        assertEquals("다이아몬드 (Diamond) | 다이아몬드 [다이아몬드 (Diamond)][다이아몬드 (Diamond)] 다이아몬드", frame(game, diamond, diamond, diamond, false));
        assertEquals("다이아몬드 (Diamond)의 것 | 다이아몬드의 것  다이아몬드의 것",
                frame(game, component(isOld, "\"of\", " + diamond), component(isOld, "\"of\", " + diamond), null, false).replace("null", ""));
        assertEquals("다이아몬드 (Diamond) | 다이아몬드 (Diamond)", frame(game, diamond, diamond, diamond, true), "a mod draws the lines itself");
        assertEquals("TNT", frame(game, component(isOld, "\"item.x.tnt\""), null, null, false), "it is the same in both");
        assertEquals("단단해요", frame(game, component(isOld, "\"item.x.diamond.tooltip\""), null, null, false), "that is no name");
        assertEquals("3개", frame(game, component(isOld, "\"item.x.pack\""), null, null, false), "Forge knows what to do with it");
        assertEquals("다이아몬드", game.run("Component name = " + diamond + "; name.getVisualOrderText(); return name.getString();"), "somebody may search by it");
        assertEquals("다이아몬드 다이아몬드 (Diamond)", game.run("Screen screen = new ChestScreen(); screen.title = " + diamond + "; screen.init(null, 1, 2);"
                + " return screen.laid + \" \" + screen.title.getVisualOrderText();"), "what puts a title in the middle has to know how long it is");
        assertEquals("다이아몬드 다이아몬드 (Diamond)",
                game.run("String name = I18n.get(\"item.x.diamond\"); return name + \" \" + gg.moru.mangchi.text.Drawn.text(name);"));
        GameLanguage.read(Collections.singletonMap(Source.key("shown", "Shiny Diamond"), "빛나는 다이아몬드"));
        GameLanguage.use((Function<String, String>) key -> key.startsWith("moru.") ? "빛나는 다이아몬드" : key);
        assertEquals("빛나는 다이아몬드 (Diamond)",
                Drawn.text(EnglishNames.row(Written.shown("Shiny Diamond"), "item.x.diamond")), "a script has given it the name");
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    @Test
    void aNameHasTheEnglishOneBesideItWhereThereIsRoom() throws Exception {
        names(false);
    }

    @Test
    void andWhereTheClassesAreThoseFromBefore() throws Exception {
        names(true);
    }

    @Test
    void theSameComponentIsDrawnAnewWhereverSomethingElseIsToBeShown() throws Exception {
        StandIn game = game(false);
        EnglishNames.show(NameStyle.BESIDE, StandIn.LOG);
        begin(game);
        String kept = "run.Kept.NAME";
        game.add("run.Kept", "public static final Component NAME = new MutableComponent(\"item.x.diamond\");");
        assertEquals("다이아몬드 (Diamond) | 다이아몬드 [다이아몬드 (Diamond)][다이아몬드 (Diamond)] 다이아몬드", frame(game, kept, kept, kept, false));
        assertEquals("다이아몬드 (Diamond)", frame(game, kept, null, null, false));
        EnglishNames.show(NameStyle.ALONE, StandIn.LOG);
        GameLanguage.useAgain();
        assertEquals("다이아몬드 | 다이아몬드 [다이아몬드][다이아몬드] 다이아몬드", frame(game, kept, kept, kept, false));
    }

    /** A game has read its language before anybody can want it read again. */
    @BeforeEach
    void theGameHasALanguage() {
        GameLanguage.reading(new Object(), new Object(), "nothing to read");
        StandIn.warnings();
    }

    @AfterEach
    void nobodyWantsIt() {
        EnglishNames.show(NameStyle.ALONE, StandIn.LOG);
        English.want(false, StandIn.LOG);
        StandIn.likeMojang("1.20.1");
    }
}
