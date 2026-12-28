package gg.moru.mangchi.search;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.core.Supply;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import gg.moru.mangchi.modpack.Insert;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Finds where the game and mods look for a name, and has them ask {@link Search} too. They do it in one of two ways. Most go
 * through all names and ask each whether what was typed is in it: a class that has a field to type into does that, and the
 * file {@code searches} names those that do it for another. The game, JEI and EMI make an index of all names once.
 */
public final class SearchRewriter implements ClassRewriter {
    private static final String OURS = Type.getInternalName(Search.class);
    private static final String LIST = "Ljava/util/List;";
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String SEQUENCE = "Ljava/lang/CharSequence;";

    /** How a mod asks whether one text is in another, and what we call that. */
    private static final Map<String, String> QUESTIONS = new HashMap<>();
    /** The same where all of a class is about names. In others that is there to see what somebody typed. */
    private static final Map<String, String> MORE_QUESTIONS = new HashMap<>();
    /** What a field to type into is called: in the game, and in the libraries that mods make their screens with. */
    private static final String[] BOXES = {"EditBox", "TextBox", "TextField", "TextInput", "SearchBox", "SearchBar", "SearchField", "SearchWidget"};
    /** Only JEI has these, but not in all its versions at the same place. */
    private static final List<String> JEI_PREFIXES = Arrays.asList(
            "mezz/jei/common/search/PrefixInfo", "mezz/jei/core/search/PrefixInfo", "mezz/jei/search/PrefixInfo");
    private static final List<String> JEI_FILTERS = Arrays.asList(
            "mezz/jei/gui/ingredients/IngredientFilter", "mezz/jei/common/ingredients/IngredientFilter", "mezz/jei/ingredients/IngredientFilter");
    /** Until 1.12. */
    private static final String JEI_TREE = "mezz/jei/suffixtree/GeneralizedSuffixTree";
    private static final String EMI = "dev/emi/emi/search/EmiSearch";
    /** The settings of some mods, which take the game's index for theirs. */
    private static final String FZZY_CONFIG = "me/fzzyhmstrs/fzzy_config/util/Searcher";

    static {
        String one = "(" + SEQUENCE + ")Z ";
        String two = "(" + SEQUENCE + SEQUENCE + ")Z ";
        QUESTIONS.put("contains" + one + "java/lang/String", "contains");
        QUESTIONS.put("contains" + two + "org/apache/commons/lang3/StringUtils", "contains");
        QUESTIONS.put("containsIgnoreCase" + two + "org/apache/commons/lang3/StringUtils", "containsIgnoreCase");
        // No word may begin with Kotlin's name: our jar has its library under another, and moves such words along.
        QUESTIONS.put("contains(" + SEQUENCE + SEQUENCE + "Z)Z kotlin/text/StringsKt", "contains");
        QUESTIONS.put("contains$default(" + SEQUENCE + SEQUENCE + "ZI" + OBJECT + ")Z kotlin/text/StringsKt", "contains");
        MORE_QUESTIONS.putAll(QUESTIONS);
        MORE_QUESTIONS.put("indexOf(" + Insert.STRING + ")I java/lang/String", "indexOf");
        MORE_QUESTIONS.put("matcher(" + SEQUENCE + ")Ljava/util/regex/Matcher; java/util/regex/Pattern", "matcher");
    }

    /** The game's own lists that ask each name. */
    private static final String[] LISTS = {"search-worlds", "search-biomes", "search-rules", "search-packs"};

    /** Those lists and what is in the file, and whether all versions of a mod compare there. */
    private final Map<String, Boolean> places = places();
    private final String box = Names.get("edit-box");
    private final String array = Names.get("suffix-array");
    /** What makes such arrays of all that is said about things. */
    private final String trees = Names.get("search-trees");

    private final Log log;

    private SearchRewriter(Log log) {
        this.log = log;
    }

    public static ClassRewriter start(Game game, Supply translations) {
        Search.start(translations);
        return new SearchRewriter(game.getLog());
    }

    private static Map<String, Boolean> places() {
        InputStream file = SearchRewriter.class.getResourceAsStream("searches");
        try (BufferedReader lines = new BufferedReader(new InputStreamReader(file, StandardCharsets.UTF_8))) {
            Map<String, Boolean> places = lines.lines().filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .collect(Collectors.toMap(line -> line.split(" ")[0], line -> !line.endsWith("?")));
            Arrays.stream(LISTS).map(Names::get).filter(Objects::nonNull).forEach(list -> places.put(list, true));
            return places;
        } catch (IOException damaged) {
            throw new IllegalStateException(damaged);
        }
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return isIndex(type) || places.containsKey(type) || bytes != null && !isGame(type) && Contains.isIn(bytes);
    }

    private boolean isIndex(String type) {
        return type.equals(array) || type.equals(trees) || type.equals(EMI) || type.equals(FZZY_CONFIG) || type.equals(JEI_TREE)
                || JEI_PREFIXES.contains(type) || JEI_FILTERS.contains(type);
    }

    private static boolean isGame(String type) {
        return type.startsWith("net/minecraft/") || type.startsWith("com/mojang/");
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        if (isIndex(node.name)) {
            return index(node);
        }
        boolean isPlace = places.containsKey(node.name);
        if (!isPlace && (isGame(node.name) || !hasBox(node))) {
            return false;
        }
        boolean changed = isPlace && looksItself(node);
        for (MethodNode method : node.methods) {
            changed |= ask(method, isPlace ? MORE_QUESTIONS : QUESTIONS);
        }
        if (!changed && isPlace && places.get(node.name)) {
            log.info(node.name + " is not as it was, and finds things only as they are named");
        }
        return changed;
    }

    /** Whether somebody types into one of its fields. No class that a server has too can have one. */
    private boolean hasBox(ClassNode node) {
        for (FieldNode field : node.fields) {
            String type = field.desc;
            if (type.charAt(0) != 'L') {
                continue;
            }
            if (box != null && type.length() == box.length() + 2 && type.startsWith(box, 1)) {
                return true;
            }
            int name = Math.max(type.lastIndexOf('/'), type.lastIndexOf('$'));
            for (String known : BOXES) {
                if (type.indexOf(known, name + 1) > 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Has the questions in a method asked to us. One about a word that is written in the code is no search. */
    private static boolean ask(MethodNode method, Map<String, String> questions) {
        if (marks(method)) {
            return false;
        }
        boolean changed = false;
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at instanceof MethodInsnNode && !isWritten(before(at))) {
                MethodInsnNode call = (MethodInsnNode) at;
                Handle ours = ours(questions, call.owner, call.name, call.desc, call.getOpcode() == Opcodes.INVOKESTATIC);
                if (ours != null) {
                    method.instructions.set(at, new MethodInsnNode(Opcodes.INVOKESTATIC, OURS, ours.getName(), ours.getDesc(), false));
                    changed = true;
                }
            } else if (at instanceof InvokeDynamicInsnNode) {
                Object[] arguments = ((InvokeDynamicInsnNode) at).bsmArgs;
                for (int i = 0; i < arguments.length; i++) {
                    Handle function = arguments[i] instanceof Handle ? (Handle) arguments[i] : null;
                    Handle ours = function == null ? null
                            : ours(questions, function.getOwner(), function.getName(), function.getDesc(), function.getTag() == Opcodes.H_INVOKESTATIC);
                    if (ours != null) {
                        arguments[i] = ours;
                        changed = true;
                    }
                }
            }
        }
        return changed;
    }

    /**
     * Whether a method cuts a name where it has what was typed, as to have that in another color. It has to know the place,
     * and there is none in what is found in another way.
     */
    private static boolean marks(MethodNode method) {
        boolean asksWhere = false;
        boolean cuts = false;
        for (AbstractInsnNode at = method.instructions.getFirst(); at != null; at = at.getNext()) {
            if (at instanceof MethodInsnNode && ((MethodInsnNode) at).owner.equals("java/lang/String")) {
                MethodInsnNode call = (MethodInsnNode) at;
                asksWhere |= call.name.endsWith("ndexOf") && call.desc.startsWith("(" + Insert.STRING);
                cuts |= call.name.equals("substring");
            }
        }
        return asksWhere && cuts;
    }

    /** What to call instead; null for what is not one of the questions. */
    private static Handle ours(Map<String, String> questions, String owner, String name, String desc, boolean isStatic) {
        String ours = questions.get(name + desc + " " + owner);
        return ours == null ? null : new Handle(
                Opcodes.H_INVOKESTATIC, OURS, ours, isStatic ? desc : "(L" + owner + ";" + desc.substring(1), false);
    }

    /** The instruction before this one, without line numbers and the like. */
    private static AbstractInsnNode before(AbstractInsnNode at) {
        AbstractInsnNode before = at.getPrevious();
        while (before != null && before.getOpcode() < 0) {
            before = before.getPrevious();
        }
        return before;
    }

    /** As it stands in the class, or as we have marked it. */
    private static boolean isWritten(AbstractInsnNode at) {
        return at instanceof LdcInsnNode
                || at instanceof InvokeDynamicInsnNode && ((InvokeDynamicInsnNode) at).desc.equals("()" + Insert.STRING);
    }

    private boolean index(ClassNode node) {
        boolean changed;
        if (node.name.equals(array)) {
            changed = keep(node, "(" + OBJECT + Insert.STRING + ")V", "(" + Insert.STRING + ")" + LIST);
        } else if (node.name.equals(JEI_TREE)) {
            changed = keep(node, "(" + Insert.STRING + "I)V", "(" + Insert.STRING + ")Lit/unimi/dsi/fastutil/ints/IntSet;");
        } else if (node.name.equals(trees) || node.name.equals(FZZY_CONFIG)) {
            changed = false;
            for (MethodNode method : node.methods) {
                for (AbstractInsnNode at : method.instructions.toArray()) {
                    changed |= isNew(at, array) && name(method, at);
                }
            }
        } else if (node.name.equals(EMI)) {
            changed = nameThose(node, array, "names") | nameThose(node, array, "aliases");
        } else if (JEI_PREFIXES.contains(node.name)) {
            changed = false;
            for (MethodNode method : new ArrayList<>(node.methods)) {
                changed |= method.name.startsWith("createStorage") && Type.getArgumentTypes(method.desc).length == 0 && beside(node, method);
            }
        } else {
            changed = nameThose(node, JEI_TREE, "searchTree") | looksItself(node);
            if (!changed) {
                // Newer ones have the things by their ids.
                return false;
            }
        }
        if (!changed) {
            throw new IllegalStateException(node.name + " has its names in another way");
        }
        return true;
    }

    /** An index gets a field for ours, and tells it of what is added and what is searched. */
    private static boolean keep(ClassNode node, String add, String search) {
        MethodNode adds = null;
        MethodNode searches = null;
        for (MethodNode method : node.methods) {
            if (method.desc.equals(add) && !Insert.isStatic(method)) {
                adds = method;
            } else if (method.desc.equals(search) && !Insert.isStatic(method) && (method.access & Opcodes.ACC_PUBLIC) != 0) {
                searches = method;
            }
        }
        if (adds == null || searches == null) {
            return false;
        }
        node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, Search.BESIDE, OBJECT, null, null));
        FieldInsnNode beside = new FieldInsnNode(Opcodes.GETFIELD, node.name, Search.BESIDE, OBJECT);
        boolean isNumber = add.endsWith("I)V");
        Insert.atStart(adds, new VarInsnNode(Opcodes.ALOAD, 0), beside,
                new VarInsnNode(Opcodes.ALOAD, 1), new VarInsnNode(isNumber ? Opcodes.ILOAD : Opcodes.ALOAD, 2),
                Insert.call(Search.class, "add", "(" + OBJECT + add.substring(1)));
        AbstractInsnNode[] ask = {new VarInsnNode(Opcodes.ALOAD, 0), beside.clone(null), new VarInsnNode(Opcodes.ALOAD, 1)};
        if (isNumber) {
            Insert.after(node, searches, new InsnNode(Opcodes.DUP), ask[0], ask[1], ask[2],
                    Insert.call(Search.class, "found", "(Ljava/util/Collection;" + OBJECT + Insert.STRING + ")V"));
        } else {
            Insert.after(node, searches, ask[0], ask[1], ask[2],
                    Insert.call(Search.class, "found", "(" + LIST + OBJECT + Insert.STRING + ")" + LIST));
        }
        return true;
    }

    private static boolean isNew(AbstractInsnNode at, String type) {
        return at.getOpcode() == Opcodes.INVOKESPECIAL && ((MethodInsnNode) at).name.equals("<init>") && ((MethodInsnNode) at).owner.equals(type);
    }

    /** What was just made is for names. @return true */
    private static boolean name(MethodNode method, AbstractInsnNode made) {
        InsnList names = new InsnList();
        names.add(new InsnNode(Opcodes.DUP));
        names.add(Insert.call(Search.class, "names", "(" + OBJECT + ")V"));
        method.instructions.insert(made, names);
        method.maxStack++;
        return true;
    }

    /** Of several indexes that a class makes, those are for names that it has in this field in the end. */
    private static boolean nameThose(ClassNode node, String index, String field) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                if (!(at instanceof FieldInsnNode) || at.getOpcode() != Opcodes.PUTFIELD && at.getOpcode() != Opcodes.PUTSTATIC
                        || !((FieldInsnNode) at).name.equals(field) || !((FieldInsnNode) at).desc.equals("L" + index + ";")) {
                    continue;
                }
                AbstractInsnNode value = before(at);
                if (isNew(value, index)) {
                    changed |= name(method, value);
                } else if (value.getOpcode() == Opcodes.ALOAD) {
                    for (AbstractInsnNode store : method.instructions.toArray()) {
                        if (store.getOpcode() == Opcodes.ASTORE && ((VarInsnNode) store).var == ((VarInsnNode) value).var && isNew(before(store), index)) {
                            changed |= name(method, before(store));
                        }
                    }
                }
            }
        }
        return changed;
    }

    /** {@code return JeiNames.beside(storage, type, prefix)} */
    private static boolean beside(ClassNode node, MethodNode method) {
        FieldNode prefix = null;
        for (FieldNode field : node.fields) {
            prefix = field.desc.equals("C") ? field : prefix;
        }
        Type type = Type.getReturnType(method.desc);
        if (prefix == null || type.getSort() != Type.OBJECT) {
            return false;
        }
        Insert.after(node, method, new LdcInsnNode(type), new VarInsnNode(Opcodes.ALOAD, 0),
                new FieldInsnNode(Opcodes.GETFIELD, node.name, prefix.name, prefix.desc),
                Insert.call(JeiNames.class, "beside", "(" + OBJECT + "Ljava/lang/Class;C)" + OBJECT),
                new TypeInsnNode(Opcodes.CHECKCAST, type.getInternalName()));
        return true;
    }

    /**
     * JEI finds the things that it has by their names until 1.19, for each that a modpack hides or adds. Those are many, and
     * the index has them all.
     */
    private static boolean looksItself(ClassNode node) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode at : method.instructions.toArray()) {
                // new TokenInfo(name, NO_PREFIX), or searchTree.search(name) until 1.12
                AbstractInsnNode next = at.getOpcode() == Opcodes.GETSTATIC && ((FieldInsnNode) at).name.equals("NO_PREFIX") ? at.getNext() : null;
                boolean isToken = next != null && next.getOpcode() == Opcodes.INVOKESPECIAL && ((MethodInsnNode) next).desc.startsWith("(" + Insert.STRING);
                boolean isSearch = at.getOpcode() == Opcodes.INVOKEVIRTUAL && ((MethodInsnNode) at).owner.equals(JEI_TREE)
                        && ((MethodInsnNode) at).name.equals("search");
                if (isToken || isSearch) {
                    method.instructions.insertBefore(at, Insert.translate(Search.class, "known"));
                    changed = true;
                }
            }
        }
        return changed;
    }
}
