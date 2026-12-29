package gg.moru.mangchi.search;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gg.moru.mangchi.StandIn;
import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Loader;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.text.GameLanguage;
import gg.moru.mangchi.text.Marks;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What somebody finds in the places that look for names, in classes that have what is changed of them. */
class SearchRewriterTest {
    private static final String SEARCHTREE = "net.minecraft.client.searchtree.";
    private static final String ARRAY = "private final List<Object> things = new ArrayList<>(); private final List<String> texts = new ArrayList<>();"
            + " public void add(Object thing, String text) { things.add(thing); texts.add(text); } public void generate() {}"
            + " public List search(String typed) { List found = new ArrayList<>(); for (int i = 0; i < things.size(); i++) {"
            + "  if (texts.get(i).contains(typed) && !found.contains(things.get(i))) found.add(things.get(i)); } return found; }";
    private static final String THINGS = "List.of(new ItemStack(\"다이아몬드\", \"공격력 7\"), new ItemStack(\"다이아몬드 검\", \"경도와 내구성\"),"
            + " new ItemStack(\"철 검\", \"도구 묶음\"))";

    @TempDir Path folder;

    @BeforeEach
    void start() {
        StandIn.likeMojang("1.20.1");
        Map<String, String> english = new HashMap<>();
        Map<String, String> korean = new HashMap<>();
        String[] rows = {"Diamond", "다이아몬드", "Diamond Sword", "다이아몬드 검", "Iron Sword", "철 검"};
        for (int i = 0; i < rows.length; i += 2) {
            english.put("item." + i, rows[i]);
            korean.put("item." + i, rows[i + 1]);
        }
        GameLanguage.running((Executor) Runnable::run);
        Marks.read(english, korean);
        Search.show(true);
    }

    @AfterEach
    void nothingWentWrong() {
        assertEquals(Collections.emptyList(), StandIn.warnings());
    }

    private ClassRewriter rewriter() {
        Game game = new Game(Loader.FABRIC, "1.20.1", folder, StandIn.LOG);
        return SearchRewriter.start(game, new Supply(game));
    }

    private StandIn with(String... packages) {
        String[] all = java.util.Arrays.copyOf(packages, packages.length + 3);
        all[packages.length] = "java.util";
        all[packages.length + 1] = "java.util.function";
        all[packages.length + 2] = "net.minecraft.world.item";
        StandIn game = new StandIn(rewriter(), all);
        game.add("net.minecraft.world.item.ItemStack", "public final List<String> lines;"
                + " public ItemStack(String... lines) { this.lines = List.of(lines); } public String toString() { return lines.get(0); }");
        return game;
    }

    /** Whether it is there yet or not, a name in English is waited for. */
    private static void waitForEnglish() throws InterruptedException {
        for (int i = 0; i < 1000 && !Search.contains("다이아몬드", "diam"); i++) {
            Thread.sleep(10);
        }
    }

    private StandIn creative() {
        StandIn game = with("net.minecraft.client.searchtree");
        game.add(SEARCHTREE + "SuffixArray", ARRAY);
        game.add(SEARCHTREE + "PlainTextSearchTree", "private final SuffixArray names; public static PlainTextSearchTree kept;"
                + " private PlainTextSearchTree(SuffixArray names) { this.names = names; }"
                + " public static PlainTextSearchTree create(List<ItemStack> all) { SuffixArray names = new SuffixArray();"
                + "  for (ItemStack item : all) for (String line : item.lines) names.add(item, line);"
                + "  names.generate(); return new PlainTextSearchTree(names); }"
                + " public List search(String typed) { return names.search(typed); }");
        return game;
    }

    private static String found(StandIn game, String typed) {
        return game.run("return PlainTextSearchTree.create(" + THINGS + ").search(\"" + typed + "\");");
    }

    @Test
    void theCreativeSearchFindsAnItemInEnglishAndByFirstLetters() throws Exception {
        StandIn game = creative();
        waitForEnglish();
        assertEquals("[다이아몬드, 다이아몬드 검]", found(game, "다이아"));
        assertEquals("[다이아몬드, 다이아몬드 검]", found(game, "diamond"));
        assertEquals("[다이아몬드 검, 철 검]", found(game, "sword"));
        assertEquals("[다이아몬드, 다이아몬드 검]", found(game, "ㄷㅇㅇㅁㄷ"));
        assertEquals("[다이아몬드 검]", found(game, "ㄷㅇㅇㅁㄷ ㄱ"));
        assertEquals("[다이아몬드 검]", found(game, "다이아몬드검"));
        assertEquals("[]", found(game, "emerald"));
        // The first letters of what is said about an item are not those of its name.
        assertEquals("[철 검]", found(game, "도구"));
        assertEquals("[]", found(game, "ㄷㄱㅁㅇ"));
    }

    /** The index stays for as long as somebody is in a world, and what it has may be called something else by then. */
    @Test
    void aThingIsFoundByWhatItWasCalledAndByWhatItIsCalledNow() throws Exception {
        StandIn game = creative();
        waitForEnglish();
        game.run("PlainTextSearchTree.kept = PlainTextSearchTree.create(" + THINGS + "); return null;");
        Map<String, String> korean = new HashMap<>();
        korean.put("item.0", "Diamond");
        korean.put("item.2", "금강석 검");
        korean.put("item.4", "철 검");
        GameLanguage.use((Function<String, String>) korean::get);
        for (int i = 0; i < 1000 && !Search.contains("다이아몬드 검", "금강석"); i++) {
            Thread.sleep(10);
        }
        String kept = "return PlainTextSearchTree.kept.search(\"%s\");";
        assertEquals("[다이아몬드, 다이아몬드 검]", game.run(String.format(kept, "diam")));
        assertEquals("[다이아몬드, 다이아몬드 검]", game.run(String.format(kept, "다이아")));
        assertEquals("[다이아몬드 검]", game.run(String.format(kept, "금강석")));
        assertEquals("[다이아몬드 검]", game.run(String.format(kept, "ㄱㄱㅅ")));
        assertEquals("[다이아몬드 검, 철 검]", game.run(String.format(kept, "sword")));
    }

    @Test
    void whatIsFoundIsInTheOrderOfAllThings() throws Exception {
        StandIn game = creative();
        waitForEnglish();
        // The third has the word in what is said about it, the first by its letters.
        assertEquals("[가 도구, 나, 간 단]", game.run("return PlainTextSearchTree.create(List.of(new ItemStack(\"가 도구\"),"
                + " new ItemStack(\"나\", \"ㄱㄷ\"), new ItemStack(\"간 단\"))).search(\"ㄱㄷ\");"));
    }

    @Test
    void turnedOffNothingElseIsFound() throws Exception {
        StandIn game = creative();
        waitForEnglish();
        Search.show(false);
        assertEquals("[]", found(game, "diamond"));
        assertEquals("[]", found(game, "ㄷㅇㅇㅁㄷ"));
        assertEquals("[다이아몬드, 다이아몬드 검]", found(game, "다이아"));
    }

    @Test
    void emiKnowsNamesFromOtherTexts() throws Exception {
        StandIn emi = with("net.minecraft.client.searchtree");
        emi.add(SEARCHTREE + "SuffixArray", ARRAY);
        emi.add("dev.emi.emi.search.EmiSearch", "public static SuffixArray names, tooltips, mods, aliases;"
                + " public static void bake(List<ItemStack> all) { SuffixArray names = new SuffixArray(); SuffixArray tooltips = new SuffixArray();"
                + "  SuffixArray mods = new SuffixArray(); SuffixArray aliases = new SuffixArray();"
                + "  for (ItemStack item : all) { names.add(item, item.lines.get(0)); tooltips.add(item, item.lines.get(1)); }"
                + "  EmiSearch.names = names; EmiSearch.tooltips = tooltips; EmiSearch.mods = mods; EmiSearch.aliases = aliases; }");
        waitForEnglish();
        assertEquals("[다이아몬드, 다이아몬드 검] [철 검] []", emi.run("dev.emi.emi.search.EmiSearch.bake(" + THINGS + ");"
                + " return dev.emi.emi.search.EmiSearch.names.search(\"diam\") + \" \" + dev.emi.emi.search.EmiSearch.names.search(\"ㅊㄱ\")"
                + " + \" \" + dev.emi.emi.search.EmiSearch.tooltips.search(\"ㄷㄱ\");"));
    }

    private static final String STORAGE = "private final Map<String, List<Object>> all = new LinkedHashMap<>();"
            + " public void put(String text, Object thing) { all.computeIfAbsent(text, t -> new ArrayList<>()).add(thing); }"
            + " public String statistics() { return \"\" + all.size(); }";

    @Test
    void jeiFindsWhatIsPutIntoTheTreeOfNames() throws Exception {
        String search = "mezz.jei.core.search.";
        StandIn jei = with("mezz.jei.core.search");
        jei.add(search + "Storages", "public interface Storage { void put(String text, Object thing);"
                + " void getSearchResults(String typed, Consumer<Collection<Object>> found); String statistics(); }"
                + " public static class Tree implements Storage { " + STORAGE
                + "  public void getSearchResults(String typed, Consumer<Collection<Object>> found) {"
                + "   all.forEach((text, things) -> { if (text.contains(typed)) found.accept(things); }); } }");
        jei.add(search + "PrefixInfo", "private final char prefix; private final Supplier<Storages.Storage> storage;"
                + " public PrefixInfo(char prefix) { this.prefix = prefix; storage = Storages.Tree::new; }"
                + " public Storages.Storage createStorage() { return storage.get(); }");
        waitForEnglish();
        String code = "Storages.Storage all = new PrefixInfo('%s').createStorage();"
                + " for (Object item : " + THINGS + ") all.put(item.toString(), item);"
                + " Set<String> found = new TreeSet<>(); all.getSearchResults(\"%s\", some -> some.forEach(one -> found.add(one.toString())));"
                + " return found + \" of \" + all.statistics();";
        assertEquals("[다이아몬드, 다이아몬드 검] of 3", jei.run(String.format(code, "\\0", "diamond")));
        assertEquals("[다이아몬드, 다이아몬드 검] of 3", jei.run(String.format(code, "\\0", "ㄷㅇㅇㅁㄷ")));
        assertEquals("[] of 3", jei.run(String.format(code, "@", "diamond")), "that is what a mod is called");
    }

    @Test
    void jeiMakesItsTreeWithABuilderToo() throws Exception {
        String search = "mezz.jei.common.search.";
        StandIn jei = with("mezz.jei.common.search");
        jei.add(search + "Storages", "public interface Storage { void getSearchResults(String typed, Consumer<Collection<Object>> found);"
                + "  void removeAll(Collection<Object> things); }"
                + " public interface Builder { void put(String text, Object thing); Storage build(); }"
                + " public static class Tree implements Storage, Builder { " + STORAGE + " public Storage build() { return this; }"
                + "  public void removeAll(Collection<Object> things) { all.values().forEach(some -> some.removeAll(things)); }"
                + "  public void getSearchResults(String typed, Consumer<Collection<Object>> found) {"
                + "   all.forEach((text, things) -> { if (text.contains(typed)) found.accept(things); }); } }");
        jei.add(search + "PrefixInfo", "private final char prefix; public PrefixInfo(char prefix) { this.prefix = prefix; }"
                + " public Storages.Builder createStorageBuilder() { return new Storages.Tree(); }");
        waitForEnglish();
        assertEquals("[다이아몬드, 다이아몬드 검] [다이아몬드 검]", jei.run(
                "Storages.Builder all = new PrefixInfo('\\0').createStorageBuilder(); List<ItemStack> things = " + THINGS + ";"
                + " for (Object item : things) all.put(item.toString(), item); Storages.Storage built = all.build();"
                + " Set<String> found = new TreeSet<>(), left = new TreeSet<>();"
                + " built.getSearchResults(\"diamond\", some -> some.forEach(one -> found.add(one.toString())));"
                + " built.removeAll(List.of(things.get(0)));"
                + " built.getSearchResults(\"diamond\", some -> some.forEach(one -> left.add(one.toString()))); return found + \" \" + left;"));
    }

    /** JEI asks for each thing that a script hides, by its whole name, and has it by that. */
    @Test
    void jeiLooksForItsOwnThingsAsBefore() throws Exception {
        StandIn jei = with("mezz.jei.ingredients");
        jei.add("mezz.jei.ingredients.Tokens", "public static final String NO_PREFIX = \"no prefix\";"
                + " public static class TokenInfo { public final String token; public TokenInfo(String token, String prefix) { this.token = token; } }");
        jei.add("mezz.jei.ingredients.IngredientFilter", "public Object own(String name) {"
                + " return new Tokens.TokenInfo(name, Tokens.NO_PREFIX).token; }");
        waitForEnglish();
        Index names = new Index();
        names.add("thing", "다이아몬드 검");
        String name = "diamond";
        assertEquals("diamond", jei.run("return new mezz.jei.ingredients.IngredientFilter().own(\"" + name + "\");"));
        String own = Search.known(new String(name));
        assertEquals(false, Search.find(names, own, true, thing -> {}));
        assertEquals(true, Search.find(names, name, true, thing -> {}));
    }

    private static final String SCREEN = "example.StorageScreen";

    private StandIn screen(String body) {
        StandIn mod = with("net.minecraft.client.gui.components", "example");
        mod.add("net.minecraft.client.gui.components.EditBox", "public String value; public EditBox(String value) { this.value = value; }");
        mod.add(SCREEN, body);
        return mod;
    }

    @Test
    void aModThatHasAFieldToTypeIntoFindsThemToo() throws Exception {
        StandIn mod = screen("private final EditBox search; public StorageScreen(String typed) { search = new EditBox(typed); }"
                + " public List<String> found(String... names) { List<String> found = new ArrayList<>(); for (String name : names) {"
                + "  if (search.value.startsWith(\"@\") ? name.contains(\"다이아\") : name.contains(search.value.toLowerCase())) found.add(name); }"
                + "  return found; }"
                + " public long count(String... names) { return Arrays.stream(names).filter(search.value::contains).count(); }");
        waitForEnglish();
        String names = "(\"다이아몬드\", \"철 검\", \"막대기\")";
        assertEquals("[다이아몬드]", mod.run("return new StorageScreen(\"Diamond\").found" + names + ";"));
        assertEquals("[철 검]", mod.run("return new StorageScreen(\"ㅊㄱ\").found" + names + ";"));
        assertEquals("[다이아몬드]", mod.run("return new StorageScreen(\"@dia\").found" + names + ";"), "it looks for what it always did");
        assertEquals("1", mod.run("return new StorageScreen(\"철검 다섯\").count(\"철 검\", \"막대\");"));
    }

    /** As a list draws the letters that were typed in another color, wherever a name has them. */
    @Test
    void whoCutsANameWhereItIsFoundDoesSoAsBefore() throws Exception {
        StandIn mod = screen("private final EditBox search; public StorageScreen(String typed) { search = new EditBox(typed); }"
                + " public boolean has(String name) { return name.contains(search.value); }"
                + " public String drawn(String name) { if (!name.contains(search.value)) return name; int at = name.indexOf(search.value);"
                + "  return name.substring(0, at) + \"[\" + search.value + \"]\" + name.substring(at + search.value.length()); }");
        waitForEnglish();
        assertEquals("true 다이아몬드", mod.run("StorageScreen all = new StorageScreen(\"diamond\"); return all.has(\"다이아몬드\") + \" \" + all.drawn(\"다이아몬드\");"));
        assertEquals("true 다이아[몬드]", mod.run("StorageScreen all = new StorageScreen(\"몬드\"); return all.has(\"다이아몬드\") + \" \" + all.drawn(\"다이아몬드\");"));
    }

    @Test
    void anotherClassIsLeftAlone() throws Exception {
        StandIn mod = with("example");
        mod.add("example.Ids", "public static boolean has(String all, String one) { return all.contains(one); }");
        waitForEnglish();
        assertEquals("false", mod.run("return Ids.has(\"다이아몬드\", \"diamond\");"));
    }

    @Test
    void aPatternFindsThemWhereAMapUsesOne() throws Exception {
        StandIn map = with("xaero.map.element");
        map.add("xaero.map.element.MapElementMenuRenderer", "public static String found(String typed, String... names) {"
                + " java.util.regex.Pattern start = java.util.regex.Pattern.compile(\"^\" + typed), any = java.util.regex.Pattern.compile(typed);"
                + " List<String> found = new ArrayList<>(); for (String name : names) { if (start.matcher(name).find()) found.add(0, name);"
                + "  else if (any.matcher(name).find()) found.add(name); } return found.toString(); }");
        waitForEnglish();
        String code = "return MapElementMenuRenderer.found(\"%s\", \"다이아몬드 검\", \"철 검\", \"검은 성\");";
        assertEquals("[다이아몬드 검, 철 검]", map.run(String.format(code, "sword")));
        assertEquals("[다이아몬드 검]", map.run(String.format(code, "d.*d")));
        assertEquals("[철 검]", map.run(String.format(code, "ㅊㄱ")));
        assertEquals("[검은 성, 다이아몬드 검, 철 검]", map.run(String.format(code, "검")));
        assertEquals("[]", map.run(String.format(code, "ㅊ.*ㄱ")));
    }

    @Test
    void aWaypointIsAtTheEndWhenItIsFoundInAnotherWay() throws Exception {
        StandIn map = with("xaero.common.gui");
        map.add("xaero.common.gui.GuiWaypoints", "public static int match(String name, String typed) { return name.indexOf(typed); }");
        assertEquals("2 5 -1", map.run("return GuiWaypoints.match(\"우리 마을\", \"리 \".trim()) + 1 + \" \""
                + " + GuiWaypoints.match(\"우리 마을\", \"ㅁㅇ\") + \" \" + GuiWaypoints.match(\"우리 마을\", \"ㅅㅈ\");"));
    }
}
