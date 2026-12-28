package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Game;
import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.ClassRewriter;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.hook.Origins;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Translates the texts mods have in their code. A mod's class marks the texts it has written ({@link Written}),
 * and the game's font and components look for a mark when they draw ({@link Drawn}). Only what is drawn is
 * another text: what a mod compares, saves or sends stays what it was, and so does everything without a mark.
 */
public final class TextInCode implements ClassRewriter {
    private enum Place {
        FONT, FOR_FONT, CONTENTS, COMPONENT, MAKER, EDIT_BOX, LANGUAGE_FILES, LANGUAGE, LANGUAGE_MANAGER, GAME
    }

    private final Map<String, Place> places = new HashMap<>();
    private final String resources = Names.get("resources");
    /** {@code setValue}; the box's other texts are a hint and a title, which are drawn like any text. */
    private final String setValue = Names.get("edit-box.set");
    /** By which a mod reads a component itself: out of a packet, out of what it has written as a string, or with a codec. */
    private final String fromPacket = Names.get("packet-names.read");
    private final String json = Names.get("component-json");
    private final List<String> fromString = Names.all("component-json.read", "component-json.lenient");
    private final String codecs = Names.get("component-codec");
    private final String codec = Names.get("stream-codec");

    private static final String STRING = "Ljava/lang/String;";
    private static final String TO_STRING = "(" + STRING + ")" + STRING;
    private static final String CONCAT = "java/lang/invoke/StringConcatFactory";
    private static final String LINK = "(Ljava/lang/invoke/MethodHandles$Lookup;" + STRING;

    private static final Handle JOIN = written(
            "join",
            LINK + "Ljava/lang/invoke/MethodType;" + STRING + STRING + "[Ljava/lang/Object;)Ljava/lang/invoke/CallSite;");
    private static final Handle TEXT = written(
            "text", LINK + "Ljava/lang/invoke/MethodType;" + STRING + STRING + ")Ljava/lang/invoke/CallSite;");
    private static final Handle CUT = instead(Drawn.class, "cut");
    private static final Handle LOAD = instead(LanguageFiles.class, "load");

    private static final String BUILDER = "java/lang/StringBuilder";
    private static final String APACHE = "org/apache/commons/lang3/StringUtils";
    /**
     * The methods mods make a text out of another with. {@link Written} has each of them, with what it is called
     * on as the first argument.
     */
    private static final Set<String> CHANGES = new HashSet<>();

    static {
        String sequence = "Ljava/lang/CharSequence;";
        String locale = "Ljava/util/Locale;";
        Collections.addAll(CHANGES,
                "format(" + STRING + "[Ljava/lang/Object;)" + STRING,
                "format(" + locale + STRING + "[Ljava/lang/Object;)" + STRING,
                "formatted([Ljava/lang/Object;)" + STRING,
                "join(" + sequence + "[" + sequence + ")" + STRING,
                "join(" + sequence + "Ljava/lang/Iterable;)" + STRING,
                "concat(" + STRING + ")" + STRING,
                "trim()" + STRING,
                "toUpperCase()" + STRING,
                "toUpperCase(" + locale + ")" + STRING,
                "toLowerCase()" + STRING,
                "toLowerCase(" + locale + ")" + STRING,
                "replace(CC)" + STRING,
                "replace(" + sequence + sequence + ")" + STRING,
                "replaceAll(" + STRING + STRING + ")" + STRING,
                "replaceFirst(" + STRING + STRING + ")" + STRING,
                "substring(I)" + STRING,
                "substring(II)" + STRING,
                "split(" + STRING + ")[" + STRING,
                "split(" + STRING + "I)[" + STRING);
    }

    private final Log log;

    private TextInCode(Log log) {
        this.log = log;
        put(Place.FONT, "font");
        put(Place.FOR_FONT, "splitter", "char-sequence");
        // What FormattedText.of gives has no name of its own.
        put(Place.CONTENTS, "literal", "formatted-1", "formatted-2", "formatted-3", "formatted-4");
        // getString puts the texts of a component together; a mod that draws what it says has their translation.
        put(Place.COMPONENT, "formatted", "component", "component-base");
        // The One Probe puts colors into a name with signs of its own; no text stands in that class.
        put(Place.MAKER, "theoneprobe-text");
        put(Place.EDIT_BOX, "edit-box");
        put(Place.LANGUAGE_FILES, "client-language");
        put(Place.LANGUAGE, "language");
        put(Place.LANGUAGE_MANAGER, "languages");
        put(Place.GAME, "game");
        List<String> readers = Names.all("packet-names.read", "component-json.read", "component-json.lenient");
        if (codecs != null && codec != null) {
            readers.add(codecs);
        }
        Constants.find(readers);
    }

    private void put(Place place, String... names) {
        Names.all(names).forEach(name -> places.put(name, place));
    }

    /** @param english the texts in the mods' code, by mod and key, as far as they are known at the moment */
    public static ClassRewriter start(Game game, Supplier<Map<String, Map<String, String>>> english) {
        GameLanguage.start(game.getLog());
        Heard.from(english);
        return new TextInCode(game.getLog());
    }

    /** Links a call to one of ours, which gets what the game called. */
    private static Handle instead(Class<?> of, String method) {
        return new Handle(Opcodes.H_INVOKESTATIC, name(of), method,
                LINK + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;)Ljava/lang/invoke/CallSite;", false);
    }

    private static Handle written(String method, String desc) {
        return new Handle(Opcodes.H_INVOKESTATIC, name(Written.class), method, desc, false);
    }

    @Override
    public boolean wants(String type, byte[] bytes) {
        return places.containsKey(type) || Constants.haveText(bytes, isGame(type));
    }

    /** What is in the game's own classes is the game's, but for what mixins bring into them. */
    private static boolean isGame(String type) {
        return type.startsWith("net/minecraft/") || type.startsWith("com/mojang/");
    }

    @Override
    public boolean rewrite(ClassNode node, Origins origins) {
        boolean changed = false;
        String mod = origins.modOf(node.name);
        for (MethodNode method : node.methods) {
            String of = mod == null ? mixedInBy(method, origins) : mod;
            changed |= of != null && mark(node, method, of);
        }
        Place place = places.get(node.name);
        if (place == null) {
            return changed;
        }
        boolean asks = false;
        for (MethodNode method : node.methods) {
            asks |= method.instructions.size() > 0 && ask(place, node, method);
        }
        if (place == Place.LANGUAGE) {
            asks &= answers(node);
        }
        // What a mod's own class makes is followed above already.
        boolean isDone = place == Place.CONTENTS || place == Place.COMPONENT || place == Place.MAKER && changed;
        if (!asks && !isDone) {
            log.info(node.name + " is not as it was; some texts stay as they are");
        }
        return changed || asks;
    }

    /** The mod whose mixin brought a method into a class of the game. */
    private static String mixedInBy(MethodNode method, Origins origins) {
        if (method.visibleAnnotations != null) {
            for (AnnotationNode annotation : method.visibleAnnotations) {
                if (annotation.desc.endsWith("/MixinMerged;")) {
                    List<Object> values = annotation.values;
                    return origins.modOf(((String) values.get(values.indexOf("mixin") + 1)).replace('.', '/'));
                }
            }
        }
        return null;
    }

    private boolean mark(ClassNode node, MethodNode method, String mod) {
        boolean changed = false;
        AbstractInsnNode next;
        for (AbstractInsnNode at = method.instructions.getFirst(); at != null; at = next) {
            next = at.getNext();
            if (at instanceof LdcInsnNode) {
                Object text = ((LdcInsnNode) at).cst;
                if (!(text instanceof String) || !Source.reads(mod, (String) text)) {
                    continue;
                }
                AbstractInsnNode call = nextOf(at);
                if (call instanceof MethodInsnNode && isForTheProgram((MethodInsnNode) call)) {
                    continue;
                }
                boolean isOld = (node.version & 0xFFFF) < Opcodes.V1_7;
                if (isNewBuilder(at.getPrevious(), call)) {
                    // Nothing on the stack says which text it began with, so that is put there again.
                    InsnList added = new InsnList();
                    added.add(new InsnNode(Opcodes.DUP));
                    added.add(marked((String) text, mod, isOld));
                    added.add(call(Written.class, "begin", "(L" + BUILDER + ";" + STRING + ")V"));
                    method.instructions.insert(call, added);
                    method.maxStack += 2;
                }
                method.instructions.insertBefore(at, marked((String) text, mod, isOld));
                method.instructions.remove(at);
                method.maxStack += isOld ? 1 : 0;
                changed = true;
            } else if (at instanceof InvokeDynamicInsnNode) {
                InvokeDynamicInsnNode call = (InvokeDynamicInsnNode) at;
                if (call.bsm.getOwner().equals(CONCAT) && call.bsm.getName().equals("makeConcatWithConstants")
                        && Source.isFrame((String) call.bsmArgs[0])) {
                    Object[] arguments = new Object[call.bsmArgs.length + 1];
                    arguments[0] = mod;
                    System.arraycopy(call.bsmArgs, 0, arguments, 1, call.bsmArgs.length);
                    call.bsm = JOIN;
                    call.bsmArgs = arguments;
                    changed = true;
                }
            } else if (at instanceof MethodInsnNode) {
                changed |= follow((MethodInsnNode) at) || tellsName(method, (MethodInsnNode) at);
            } else if (at.getOpcode() == Opcodes.GETSTATIC && ((FieldInsnNode) at).owner.equals(codecs)
                    && ((FieldInsnNode) at).desc.equals("L" + codec + ";")) {
                method.instructions.insert(at, new TypeInsnNode(Opcodes.CHECKCAST, codec));
                method.instructions.insert(at, call(Kept.class, "naming", "(Ljava/lang/Object;)Ljava/lang/Object;"));
                changed = true;
            }
        }
        return changed;
    }

    /** What a mod reads as a component is what somebody has called something of that mod's. */
    private boolean tellsName(MethodNode method, MethodInsnNode call) {
        boolean isRead = call.name.equals(fromPacket) && call.desc.startsWith("()Lnet/minecraft/")
                || call.owner.equals(json) && fromString.contains(call.name) && call.desc.startsWith("(" + STRING);
        if (isRead) {
            method.instructions.insert(call, call(Kept.class, "named", "(Ljava/lang/Object;)V"));
            method.instructions.insert(call, new InsnNode(Opcodes.DUP));
            method.maxStack++;
        }
        return isRead;
    }

    /**
     * Linked when it is first met. A constant made at run time does the same, but only from Java 11 on and slower.
     *
     * @param isOld a class from before Java 7 can't link anything, and asks each time
     */
    private static InsnList marked(String text, String mod, boolean isOld) {
        InsnList marked = new InsnList();
        if (isOld) {
            marked.add(new LdcInsnNode(mod));
            marked.add(new LdcInsnNode(text));
            marked.add(call(Written.class, "of", "(" + STRING + STRING + ")" + STRING));
        } else {
            marked.add(new InvokeDynamicInsnNode("text", "()" + STRING, TEXT, text, mod));
        }
        return marked;
    }

    /** The instruction after this one, without line numbers and the like. */
    private static AbstractInsnNode nextOf(AbstractInsnNode at) {
        AbstractInsnNode next = at.getNext();
        while (next != null && next.getOpcode() < 0) {
            next = next.getNext();
        }
        return next;
    }

    /** Where a text goes that nobody plays to read: the log, an error, the names Kotlin checks its parameters by. */
    private static boolean isForTheProgram(MethodInsnNode call) {
        // Our own jar has Kotlin under another name, and its strings are renamed along with it.
        return call.owner.endsWith("/jvm/internal/Intrinsics")
                || call.owner.startsWith("org/slf4j/") || call.owner.startsWith("org/apache/logging/")
                || call.name.equals("<init>") && (call.owner.endsWith("Exception") || call.owner.endsWith("Error"));
    }

    /** Whether a text between these is what {@code new StringBuilder(text)} begins with. */
    private static boolean isNewBuilder(AbstractInsnNode before, AbstractInsnNode after) {
        return before != null && before.getOpcode() == Opcodes.DUP
                && before.getPrevious() != null && before.getPrevious().getOpcode() == Opcodes.NEW
                && after instanceof MethodInsnNode && ((MethodInsnNode) after).name.equals("<init>")
                && ((MethodInsnNode) after).owner.equals(BUILDER)
                && ((MethodInsnNode) after).desc.equals("(" + STRING + ")V");
    }

    /** Has a text that is made out of another remember that one. */
    private static boolean follow(MethodInsnNode call) {
        boolean isFollowed = call.owner.equals("java/lang/String")
                ? CHANGES.contains(call.name + call.desc)
                : call.owner.equals(APACHE) ? call.name.equals("replace") && call.desc.equals("(" + STRING + STRING + STRING + ")" + STRING)
                : call.owner.equals(BUILDER)
                        && (call.name.equals("append") && call.desc.startsWith("(" + STRING) || call.name.equals("toString"));
        if (!isFollowed) {
            return false;
        }
        if (call.getOpcode() != Opcodes.INVOKESTATIC) {
            call.desc = "(L" + call.owner + ";" + call.desc.substring(1);
            call.setOpcode(Opcodes.INVOKESTATIC);
        }
        call.owner = name(Written.class);
        return true;
    }

    private boolean ask(Place place, ClassNode node, MethodNode method) {
        boolean isStatic = (method.access & Opcodes.ACC_STATIC) != 0;
        Type[] arguments = Type.getArgumentTypes(method.desc);
        InsnList added = new InsnList();
        switch (place) {
            case FONT:
                if (method.desc.startsWith("(" + STRING + "I") && method.desc.endsWith(")" + STRING)) {
                    // A mod goes on behind what it gets here, in the text that it has given.
                    return cuts(node, method);
                }
                if (!isStatic && (method.access & Opcodes.ACC_PRIVATE) == 0 && !method.name.startsWith("<")) {
                    int at = 1;
                    for (Type argument : arguments) {
                        if (argument.getDescriptor().equals(STRING)) {
                            replace(added, at, "text");
                        }
                        at += argument.getSize();
                    }
                }
                return atStart(method, added);
            case FOR_FONT:
                // splitLines(text, width, style), and forward(text, style) and its like.
                boolean isMade = isStatic
                        ? arguments.length > 1 && arguments[1].getSort() == Type.OBJECT && (method.access & Opcodes.ACC_SYNTHETIC) == 0
                        : method.desc.endsWith(")Ljava/util/List;");
                if (isMade && arguments[0].getDescriptor().equals(STRING)) {
                    replace(added, isStatic ? 0 : 1, "text");
                }
                return atStart(method, added);
            case CONTENTS:
                return says(method);
            case COMPONENT:
                // Until 1.18 it is the component itself that says its text.
                return says(method) | followAll(method);
            case MAKER:
                return followAll(method);
            case EDIT_BOX:
                if (method.name.equals(setValue) && method.desc.equals("(" + STRING + ")V")) {
                    replace(added, 1, "edited");
                }
                return atStart(method, added);
            case LANGUAGE_FILES:
                if (method.name.equals("<init>") && method.desc.startsWith("(Ljava/util/Map;")) {
                    added.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    added.add(call(GameLanguage.class, "read", "(Ljava/util/Map;)Ljava/util/Map;"));
                    added.add(new VarInsnNode(Opcodes.ASTORE, 1));
                }
                return afterSuper(node, method, added);
            case LANGUAGE:
                if (isStatic && method.desc.equals("(L" + node.name + ";)V")) {
                    added.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    added.add(call(GameLanguage.class, "use", "(Ljava/lang/Object;)V"));
                }
                return after(method, Opcodes.PUTSTATIC, node.name, added);
            case LANGUAGE_MANAGER:
                boolean reads = false;
                for (AbstractInsnNode at : method.instructions.toArray()) {
                    if (at.getOpcode() == Opcodes.INVOKESTATIC && readsLanguage(((MethodInsnNode) at).desc)) {
                        MethodInsnNode call = (MethodInsnNode) at;
                        Handle game = new Handle(Opcodes.H_INVOKESTATIC, call.owner, call.name, call.desc, call.itf);
                        method.instructions.set(at, new InvokeDynamicInsnNode("load", call.desc, LOAD, game));
                        reads = true;
                    }
                }
                if (!isStatic && method.desc.endsWith(")V") && arguments.length == 1 && isResourceManager(arguments[0])) {
                    added.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    added.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    added.add(new LdcInsnNode(method.name));
                    added.add(call(
                            GameLanguage.class, "reading", "(Ljava/lang/Object;Ljava/lang/Object;" + STRING + ")V"));
                }
                return atStart(method, added) | reads;
            default:
                if (method.name.equals("<init>")) {
                    added.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    added.add(call(GameLanguage.class, "running", "(Ljava/lang/Object;)V"));
                }
                return afterSuper(node, method, added);
        }
    }

    /** {@code consumer.accept(style, text)}; the one without a style is for code that reads the text. */
    private static boolean says(MethodNode method) {
        boolean changed = false;
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at.getOpcode() == Opcodes.INVOKEINTERFACE
                    && ((MethodInsnNode) at).desc.endsWith(";" + STRING + ")Ljava/util/Optional;")) {
                method.instructions.insertBefore(at, call(Drawn.class, "text", TO_STRING));
                changed = true;
            }
        }
        return changed;
    }

    /** For a class of the game that makes texts out of others: they remember those. */
    public static boolean followAll(MethodNode method) {
        boolean changed = false;
        for (AbstractInsnNode at : method.instructions.toArray()) {
            changed |= at instanceof MethodInsnNode && follow((MethodInsnNode) at);
        }
        return changed;
    }

    private boolean isResourceManager(Type type) {
        return type.getSort() == Type.OBJECT && type.getInternalName().equals(resources);
    }

    /** {@code ClientLanguage.loadFrom(packs, languages, isRightToLeft)}, before 1.19.4 without the last. */
    private boolean readsLanguage(String desc) {
        Type[] arguments = Type.getArgumentTypes(desc);
        return arguments.length > 1 && isResourceManager(arguments[0]) && arguments[1].getDescriptor().equals("Ljava/util/List;");
    }

    /**
     * Has the languages be asked for a row by code that does not know what the game calls its method for that:
     * they become a {@link Function}. A language mods put around another one asks that.
     */
    private static boolean answers(ClassNode node) {
        MethodNode get = null;
        for (MethodNode method : node.methods) {
            boolean isStatic = (method.access & Opcodes.ACC_STATIC) != 0;
            if (!isStatic && method.desc.equals("(" + STRING + STRING + ")" + STRING)) {
                get = method;
            } else if (!isStatic && get == null && method.desc.equals(TO_STRING)) {
                get = method;
            }
        }
        if (get == null) {
            return false;
        }
        MethodNode apply = new MethodNode(
                Opcodes.ACC_PUBLIC, "apply", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        apply.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        apply.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        apply.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, "java/lang/String"));
        if (!get.desc.equals(TO_STRING)) {
            apply.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        }
        apply.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, get.name, get.desc, false));
        apply.instructions.add(new InsnNode(Opcodes.ARETURN));
        apply.maxStack = 3;
        apply.maxLocals = 2;
        node.methods.add(apply);
        node.interfaces.add(name(Function.class));
        return true;
    }

    /** The font asks its splitter for as much of a text as fits, and gives that to the mod. */
    private static boolean cuts(ClassNode node, MethodNode method) {
        boolean changed = false;
        for (AbstractInsnNode at : method.instructions.toArray()) {
            if (at.getOpcode() != Opcodes.INVOKEVIRTUAL) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) at;
            Type[] arguments = Type.getArgumentTypes(call.desc);
            if (!call.owner.equals(node.name) && call.owner.startsWith("net/minecraft/") && arguments.length == 3
                    && call.desc.startsWith("(" + STRING + "I") && call.desc.endsWith(")" + STRING)) {
                Handle game = new Handle(Opcodes.H_INVOKEVIRTUAL, call.owner, call.name, call.desc, false);
                method.instructions.set(at, new InvokeDynamicInsnNode(
                        "cut", "(L" + call.owner + ";" + call.desc.substring(1), CUT, game));
                changed = true;
            }
        }
        return changed;
    }

    private static void replace(InsnList added, int variable, String by) {
        added.add(new VarInsnNode(Opcodes.ALOAD, variable));
        added.add(call(Drawn.class, by, TO_STRING));
        added.add(new VarInsnNode(Opcodes.ASTORE, variable));
    }

    private static boolean atStart(MethodNode method, InsnList added) {
        boolean any = added.size() > 0;
        method.maxStack = Math.max(method.maxStack, 3);
        method.instructions.insert(added);
        return any;
    }

    /** Later in a constructor the game's classes may have dropped what they don't need any more, even {@code this}. */
    private static boolean afterSuper(ClassNode node, MethodNode method, InsnList added) {
        return after(method, Opcodes.INVOKESPECIAL, node.superName, added);
    }

    /** @param of whose field or method the instruction before {@code added} is about */
    private static boolean after(MethodNode method, int opcode, String of, InsnList added) {
        for (AbstractInsnNode at = method.instructions.getFirst(); at != null && added.size() > 0; at = at.getNext()) {
            String owner = at instanceof MethodInsnNode ? ((MethodInsnNode) at).owner
                    : at instanceof FieldInsnNode ? ((FieldInsnNode) at).owner : null;
            if (at.getOpcode() == opcode && of.equals(owner)) {
                method.maxStack = Math.max(method.maxStack, 3);
                method.instructions.insert(at, added);
                return true;
            }
        }
        return false;
    }

    private static MethodInsnNode call(Class<?> owner, String method, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, name(owner), method, desc, false);
    }

    private static String name(Class<?> type) {
        return Type.getInternalName(type);
    }
}
