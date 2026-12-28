package gg.moru.mangchi.text;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Names;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.Collections;

/**
 * Tells what somebody says from what the game and the mods say, where the game makes lines of a message for the chat. The
 * game has a text with a key around the words of a player. Many servers and mods have only his name in front of them.
 */
public final class Chat {
    /** Stands for all keys that the game has for that. */
    private static final String SAID = "chat.type.text";
    private static final String BEHIND_A_NAME = ">:|\u00bb\u203a\u2192\u226b\u279c\u27a4\u25b6";
    /** A rank and a guild may stand before the name, and further on somebody is only spoken of. */
    private static final int FURTHEST = 64;

    private static volatile Log log;
    private static boolean isOff;

    // From the game to the names of who is on the server.
    private static Method instance;
    private static Method connection;
    private static Method players;
    private static Method profile;
    private static Method name;

    private Chat() {}

    static void start(Log log) {
        Chat.log = log;
    }

    /** Until {@link Drawn#saidEnds}. */
    public static void begins(Object message) {
        Drawn.said(Drawn.isHere() ? key("", message, Pieces.plain(message)) : "");
    }

    /**
     * @param key that of the whole message, or nothing
     * @param message any object of the game's
     * @param text what the message says
     */
    public static String key(String key, Object message, String text) {
        if (isOff || text.isEmpty() || Drawn.isMessage(key)) {
            return key;
        }
        try {
            for (Object player : players(message)) {
                if (isBy(String.valueOf(name.invoke(profile.invoke(player))), text)) {
                    return SAID;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException problem) {
            isOff = true;
            log.warn("nobody can tell who says something in the chat", problem);
        }
        return key;
    }

    private static Collection<?> players(Object message) throws ReflectiveOperationException {
        if (name == null) {
            Class<?> game = Names.type("game", message);
            instance = method(game, game, null);
            connection = method(game, null, "game.connection");
            players = method(connection.getReturnType(), Collection.class, "connection.players");
            profile = method(Names.type("player-info", message), null, "player-info.profile");
            // The later ones are records.
            Class<?> type = profile.getReturnType();
            Method named;
            try {
                named = type.getMethod("name");
            } catch (NoSuchMethodException older) {
                named = type.getMethod("getName");
            }
            name = named;
        }
        Object game = instance.invoke(null);
        Object server = game == null ? null : connection.invoke(game);
        return server == null ? Collections.emptyList() : (Collection<?>) players.invoke(server);
    }

    /** @param place its name in our lists; null for the one that gives the only object there is of its class */
    private static Method method(Class<?> of, Class<?> gives, String place) throws NoSuchMethodException {
        for (Method method : of.getMethods()) {
            boolean isIt = place == null ? Modifier.isStatic(method.getModifiers()) : Names.is(place, method.getName());
            if (isIt && method.getParameterCount() == 0 && (gives == null || method.getReturnType() == gives)) {
                return method;
            }
        }
        throw new NoSuchMethodException(of + " has no " + place);
    }

    /** {@code <Steve> hello}, {@code [VIP] Steve: hello} and {@code Steve \u00bb hello}, but not {@code Steve has died}. */
    static boolean isBy(String name, String text) {
        for (int at = text.indexOf(name); at >= 0 && at <= FURTHEST && !name.isEmpty(); at = text.indexOf(name, at + 1)) {
            boolean isWhole = at == 0 || !isOfName(text.charAt(at - 1)) || at > 1 && text.charAt(at - 2) == Dictionary.COLOR;
            boolean isSign = false;
            int end = at + name.length();
            while (end < text.length() && !isOfName(text.charAt(end))) {
                isSign |= BEHIND_A_NAME.indexOf(text.charAt(end)) >= 0;
                end += text.charAt(end) == Dictionary.COLOR ? 2 : 1;
            }
            if (isWhole && isSign && end < text.length()) {
                return true;
            }
        }
        return false;
    }

    private static boolean isOfName(char c) {
        return c == '_' || Character.isLetterOrDigit(c);
    }
}
