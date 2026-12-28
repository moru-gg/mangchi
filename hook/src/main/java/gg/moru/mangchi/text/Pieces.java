package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Names;
import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * A text that the game has in several pieces, each with a style of its own, where a file of the modpack has it as one: a
 * mod has made them of the marks in the file, or shows some of the words in another colour. Each piece says too little to
 * be known, or would be put behind the others in the order of the English.
 */
public final class Pieces {
    /** What the game asks of who goes through a text: nothing to go on, and anything to stop. */
    private static final Optional<Object> GO_ON = Optional.empty();
    private static final Optional<Object> STOP = Optional.of(GO_ON);
    private static final int KEPT = 256;

    private static volatile Log log;
    private static volatile Pieces known;
    private static volatile boolean isOff;

    // Of the text we are at. Only on the game's thread.
    private static final StringBuilder ALL = new StringBuilder();
    private static final List<String> TEXTS = new ArrayList<>();
    private static final List<Object> STYLES = new ArrayList<>();

    /** {@code text.visit(visitor, style)} */
    public interface Visit {
        Object visit(Object text, Object visitor, Object style);
    }

    private final Class<?> component;
    private final Function<Object, Object> siblings;
    private final BiFunction<Object, Object, Object> visit;
    private final Visit visitWithStyles;
    private final Object visitor;
    private final Object visitorOfAll;
    private final Object visitorOfStyles;
    private final Object noStyle;
    private final Method of;
    private final Method composite;
    private final Shown[] shown = new Shown[KEPT];

    /** One that was put together, since many mods make the same component again for every frame. */
    private static final class Shown {
        final long hash;
        final Object[] styles;
        final Object text;
        final int language;

        Shown(long hash, Object[] styles, Object text, int language) {
            this.hash = hash;
            this.styles = styles;
            this.text = text;
            this.language = language;
        }
    }

    static void start(Log log) {
        Pieces.log = log;
    }

    /** Links what the game's font does with a text before all else. */
    public static CallSite whole(MethodHandles.Lookup caller, String name, MethodType type) {
        try {
            Pieces pieces = known;
            if (pieces == null || pieces.of.getDeclaringClass() != type.returnType()) {
                pieces = new Pieces(caller, type.returnType());
                known = pieces;
            }
            MethodHandle whole = MethodHandles.lookup()
                    .findVirtual(Pieces.class, "whole", MethodType.methodType(Object.class, Object.class));
            return new ConstantCallSite(whole.bindTo(pieces).asType(type));
        } catch (Throwable problem) {
            log.warn("texts in several pieces stay as they are", problem);
            return new ConstantCallSite(MethodHandles.identity(type.returnType()));
        }
    }

    /** @param text the game's interface for all texts, with the two for who goes through one inside of it */
    @SuppressWarnings("unchecked")
    private Pieces(MethodHandles.Lookup game, Class<?> text) throws Throwable {
        component = Names.type("component", text);
        siblings = lambda(game, Function.class, "apply", MethodType.methodType(Object.class, Object.class),
                game.unreflect(method(component, "component.siblings")));
        Method visit = null;
        Method visitWithStyles = null;
        Method of = null;
        Method composite = null;
        for (Method method : text.getMethods()) {
            Class<?>[] parameters = method.getParameterTypes();
            if (Modifier.isStatic(method.getModifiers())) {
                of = parameters.length == 2 && parameters[0] == String.class ? method : of;
                composite = parameters.length == 1 && parameters[0] == List.class ? method : composite;
            } else if (method.getReturnType() == Optional.class) {
                visit = parameters.length == 1 ? method : visit;
                visitWithStyles = parameters.length == 2 ? method : visitWithStyles;
            }
        }
        this.of = of;
        this.composite = composite;
        this.visit = lambda(game, BiFunction.class, "apply",
                MethodType.methodType(Object.class, Object.class, Object.class), game.unreflect(visit));
        this.visitWithStyles = lambda(game, Visit.class, "visit",
                MethodType.methodType(Object.class, Object.class, Object.class, Object.class), game.unreflect(visitWithStyles));
        visitor = visitor(game, visit.getParameterTypes()[0], "say");
        visitorOfAll = visitor(game, visit.getParameterTypes()[0], "add");
        visitorOfStyles = visitor(game, visitWithStyles.getParameterTypes()[0], "style");
        noStyle = empty(visitWithStyles.getParameterTypes()[1]);
        of.setAccessible(true);
        composite.setAccessible(true);
    }

    private static Method method(Class<?> of, String place) throws NoSuchMethodException {
        for (Method method : of.getMethods()) {
            if (Names.is(place, method.getName()) && method.getParameterCount() == 0) {
                return method;
            }
        }
        throw new NoSuchMethodException(of + " has no " + place);
    }

    /** The style that says nothing is the only one of its type that it has itself. */
    private static Object empty(Class<?> style) throws ReflectiveOperationException {
        for (Field field : style.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == style) {
                field.setAccessible(true);
                return field.get(null);
            }
        }
        throw new NoSuchFieldException(style + " has no empty one");
    }

    /** Calls {@code method} without knowing its types, and as fast as the game's own code does. */
    private static <T> T lambda(MethodHandles.Lookup game, Class<T> type, String name, MethodType general, MethodHandle method)
            throws Throwable {
        return type.cast(LambdaMetafactory.metafactory(game, name, MethodType.methodType(type), general, method, method.type())
                .getTarget().invoke());
    }

    /** One of the game's that hands on what it gets to a method of ours. */
    private static Object visitor(MethodHandles.Lookup game, Class<?> type, String method) throws Throwable {
        for (Method accept : type.getMethods()) {
            if (Modifier.isAbstract(accept.getModifiers())) {
                MethodType gets = MethodType.methodType(accept.getReturnType(), accept.getParameterTypes());
                MethodType takes = gets.parameterCount() == 2 ? gets.changeParameterType(0, Object.class) : gets;
                MethodHandle ours = game.findStatic(Pieces.class, method, takes);
                return LambdaMetafactory.metafactory(game, accept.getName(), MethodType.methodType(type), gets, ours, gets)
                        .getTarget().invoke();
            }
        }
        throw new NoSuchMethodException(type + " takes nothing");
    }

    // Called by the game when it goes through a text.

    public static Optional<?> say(String text) {
        if (ALL.length() + text.length() > Origin.LONGEST || Drawn.language().dictionary.isTranslated(text)) {
            return STOP;
        }
        ALL.append(text);
        TEXTS.add(text);
        return GO_ON;
    }

    public static Optional<?> add(String text) {
        ALL.append(text);
        return GO_ON;
    }

    public static Optional<?> style(Object style, String text) {
        STYLES.add(style);
        return GO_ON;
    }

    /** What {@code text} says as it was written. Nothing before anything was drawn, or on another thread. */
    static String plain(Object text) {
        Pieces pieces = known;
        if (pieces == null || !Drawn.isHere()) {
            return "";
        }
        ALL.setLength(0);
        pieces.visit.apply(text, pieces.visitorOfAll);
        return ALL.toString();
    }

    /** What to show for {@code text}: itself, unless it is made of several pieces and there is a translation of them all. */
    private Object whole(Object text) {
        if (isOff || !component.isInstance(text) || !Drawn.isLooking() || ((List<?>) siblings.apply(text)).isEmpty()) {
            return text;
        }
        try {
            ALL.setLength(0);
            TEXTS.clear();
            if (visit.apply(text, visitor) != GO_ON) {
                return text;
            }
            Language language = Drawn.language();
            String translation = language.dictionary.whole(ALL);
            return translation == null || Origin.hasOwn(TEXTS.toArray()) ? text : shown(text, translation, language);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError problem) {
            isOff = true;
            log.warn("texts in several pieces stay as they are", problem);
            return text;
        }
    }

    private Object shown(Object text, String translation, Language language) throws ReflectiveOperationException {
        STYLES.clear();
        visitWithStyles.visit(text, visitorOfStyles, noStyle);
        long hash = 31L * translation.hashCode() + TEXTS.size();
        Shown last = shown[(int) hash & KEPT - 1];
        if (last != null && last.hash == hash && last.language == language.number && hasStyles(last)) {
            return last.text;
        }
        if (STYLES.size() != TEXTS.size()) {
            return text;
        }
        Runs<Object> runs = new Runs<>();
        for (int i = 0; i < TEXTS.size(); i++) {
            runs.add(STYLES.get(i), TEXTS.get(i));
        }
        List<Object> pieces = new ArrayList<>();
        ReflectiveOperationException[] problem = new ReflectiveOperationException[1];
        runs.over(translation, (style, piece) -> {
            try {
                pieces.add(of.invoke(null, piece, style));
            } catch (ReflectiveOperationException unexpected) {
                problem[0] = unexpected;
            }
        });
        if (problem[0] != null) {
            throw problem[0];
        }
        Object whole = composite.invoke(null, pieces);
        shown[(int) hash & KEPT - 1] = new Shown(hash, STYLES.toArray(), whole, language.number);
        return whole;
    }

    private static boolean hasStyles(Shown shown) {
        if (shown.styles.length != STYLES.size()) {
            return false;
        }
        for (int i = 0; i < shown.styles.length; i++) {
            if (!shown.styles[i].equals(STYLES.get(i))) {
                return false;
            }
        }
        return true;
    }
}
