package gg.moru.mangchi.text;

import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/** A language where the game has no object for one, as until 1.12: only rows, and it has to know itself where they go. */
public interface Rows extends Function<String, String> {
    /** The game shows this one from now on. */
    void use() throws ReflectiveOperationException;

    /** All that it says, by the keys. */
    Map<String, String> rows();

    /** The same language, but for what it says. */
    Rows with(Map<String, String> rows);

    /**
     * The game goes through others that say the same, and everybody asks again.
     *
     * @return ends that
     */
    Runnable through(UnaryOperator<Map<String, String>> others) throws ReflectiveOperationException;
}
