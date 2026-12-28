package gg.moru.mangchi.v1_12;

import gg.moru.mangchi.core.Log;
import gg.moru.mangchi.hook.Names;
import gg.moru.mangchi.text.Chat;
import gg.moru.mangchi.text.Drawn;
import java.lang.reflect.Method;

/** Called where the game makes lines of a message for the chat, or of what is on a sign. */
public final class OldChat {
    private static volatile Log log;
    private static boolean isOff;

    private OldChat() {}

    static void start(Log log) {
        OldChat.log = log;
    }

    /** Until {@link Drawn#saidEnds}. */
    public static void begins(Object message) {
        Drawn.said(key(message));
    }

    private static String key(Object message) {
        if (isOff || message == null) {
            return "";
        }
        try {
            Class<?> type = message.getClass();
            String key = Names.is("old-message", type.getName()) ? (String) Members.method(type, "old-message.key").invoke(message) : "";
            Method all = Members.method(Names.type("old-text", message), "old-text.all");
            return Chat.key(key, message, (String) all.invoke(message));
        } catch (ReflectiveOperationException | RuntimeException problem) {
            isOff = true;
            log.warn("nobody can tell who says something in the chat", problem);
            return "";
        }
    }
}
